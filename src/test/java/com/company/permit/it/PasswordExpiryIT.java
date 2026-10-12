package com.company.permit.it;

import com.company.permit.framework.cache.CacheKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static com.company.permit.it.ItFixtures.PASSWORD;
import static com.company.permit.it.ItFixtures.T_RD;
import static com.company.permit.it.ItFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密码过期强制改密（sys.pwd.expireDays，默认 90 天，0 表示不启用）。
 */
class PasswordExpiryIT extends AbstractApiIT {

    private static final String KEY = "sys.pwd.expireDays";
    private static final String SAFE_ENDPOINT = "/api/system/role/options";

    @AfterEach
    void restore() {
        setExpireDays("90");
        jdbc.update("UPDATE sys_user SET pwd_update_time = NULL, pwd_reset_flag = '0', "
                + "create_time = NOW(), password = (SELECT p FROM (SELECT password AS p FROM sys_user WHERE user_id = 9101) t) "
                + "WHERE user_id = ?", id(T_RD));
        ItFixtures.clearRedis(redis);
    }

    @Test
    void theExpiryParameterIsSeededWithA90DayDefault() {
        assertEquals("90", jdbc.queryForObject("SELECT config_value FROM sys_config WHERE config_key = ?", String.class, KEY));
    }

    @Test
    void anExpiredPasswordForcesAChangeAtLogin() {
        passwordChangedDaysAgo(91);
        Resp login = loginResp();
        assertOk(login);
        assertTrue(login.data().path("pwdResetRequired").asBoolean(), login.toString());

        String token = login.data().path("token").asText();
        Resp info = callWithToken(HttpMethod.GET, "/api/auth/info", token, null);
        assertOk(info);
        assertTrue(info.data().path("pwdResetRequired").asBoolean(), info.toString());

        assertFail(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null), 200, "A01007");
        assertOk(callWithToken(HttpMethod.GET, "/api/system/profile", token, null));
        assertOk(callWithToken(HttpMethod.POST, "/api/auth/logout", token, null));
    }

    @Test
    void aPasswordInsideThePeriodIsNotForced() {
        passwordChangedDaysAgo(89);
        Resp login = loginResp();
        assertOk(login);
        assertFalse(login.data().path("pwdResetRequired").asBoolean(), login.toString());
        assertOk(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, login.data().path("token").asText(), null));
    }

    @Test
    void expiryCanBeSwitchedOff() {
        setExpireDays("0");
        passwordChangedDaysAgo(5000);
        Resp login = loginResp();
        assertOk(login);
        assertFalse(login.data().path("pwdResetRequired").asBoolean(), login.toString());
    }

    @Test
    void accountsThatNeverChangedTheirPasswordAgeFromTheirCreateTime() {
        jdbc.update("UPDATE sys_user SET pwd_update_time = NULL, create_time = DATE_SUB(NOW(), INTERVAL 100 DAY) WHERE user_id = ?", id(T_RD));
        assertTrue(loginResp().data().path("pwdResetRequired").asBoolean());

        jdbc.update("UPDATE sys_user SET create_time = DATE_SUB(NOW(), INTERVAL 5 DAY) WHERE user_id = ?", id(T_RD));
        assertFalse(loginResp().data().path("pwdResetRequired").asBoolean());
    }

    @Test
    void changingThePasswordCompletesTheForcedChangeAndRestartsTheClock() {
        passwordChangedDaysAgo(120);
        String token = loginResp().data().path("token").asText();

        Map<String, Object> body = new HashMap<>();
        body.put("oldPassword", PASSWORD);
        body.put("newPassword", "Newer@123456");
        body.put("confirmPassword", "Newer@123456");
        assertOk(callWithToken(HttpMethod.PUT, "/api/system/profile/password", token, body));

        assertFail(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null), 401, "A01001");

        ItFixtures.clearLoginGuards(redis);
        Resp relogin = attemptLogin(T_RD, "Newer@123456", null);
        assertOk(relogin);
        assertFalse(relogin.data().path("pwdResetRequired").asBoolean(), relogin.toString());
        assertOk(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, relogin.data().path("token").asText(), null));

        Long ageSeconds = jdbc.queryForObject(
                "SELECT TIMESTAMPDIFF(SECOND, pwd_update_time, NOW()) FROM sys_user WHERE user_id = ?", Long.class, id(T_RD));
        assertNotNull(ageSeconds);
        assertTrue(Math.abs(ageSeconds) < 60, "pwd_update_time 应刷新为当前时间: " + ageSeconds);
    }

    @Test
    void theNewPasswordMustDifferFromTheExpiredOne() {
        passwordChangedDaysAgo(120);
        String token = loginResp().data().path("token").asText();

        Map<String, Object> body = new HashMap<>();
        body.put("oldPassword", PASSWORD);
        body.put("newPassword", PASSWORD);
        body.put("confirmPassword", PASSWORD);
        assertFail(callWithToken(HttpMethod.PUT, "/api/system/profile/password", token, body), 200, "C01003");
        assertFail(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null), 200, "A01007");
    }

    @Test
    void expiryTakesEffectInsideALiveSessionWhenThePolicyIsTightened() {
        passwordChangedDaysAgo(2);
        String token = loginResp().data().path("token").asText();
        assertOk(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null));

        assertOk(put("admin", "/api/system/config", configBody("1")));

        assertFail(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null), 200, "A01007");
        assertOk(callWithToken(HttpMethod.GET, "/api/system/profile", token, null));
    }

    @Test
    void relaxingThePolicyLiftsTheRestrictionInsideALiveSession() {
        passwordChangedDaysAgo(100);
        String token = loginResp().data().path("token").asText();
        assertFail(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null), 200, "A01007");

        assertOk(put("admin", "/api/system/config", configBody("365")));

        assertOk(callWithToken(HttpMethod.GET, SAFE_ENDPOINT, token, null));
    }

    @Test
    void anAdminResetStillForcesAChangeRegardlessOfThePolicy() {
        setExpireDays("0");
        assertOk(put("admin", "/api/system/user/resetPwd", Collections.singletonMap("userId", id(T_RD))));
        ItFixtures.clearLoginGuards(redis);
        String initial = jdbc.queryForObject("SELECT config_value FROM sys_config WHERE config_key = 'sys.user.initPassword'", String.class);
        Resp login = attemptLogin(T_RD, initial, null);
        assertOk(login);
        assertTrue(login.data().path("pwdResetRequired").asBoolean(), login.toString());
    }

    @Test
    void theExpiryParameterIsValidated() {
        for (String bad : new String[]{"-1", "3651", "abc", "1.5", "99999999999"}) {
            assertFail(put("admin", "/api/system/config", configBody(bad)), 200, "B05002");
        }
        for (String good : new String[]{"0", "30", "3650"}) {
            assertOk(put("admin", "/api/system/config", configBody(good)));
        }
        assertEquals("3650", jdbc.queryForObject("SELECT config_value FROM sys_config WHERE config_key = ?", String.class, KEY));
    }

    // ---------------------------------------------------------------- helpers

    private Resp loginResp() {
        ItFixtures.clearLoginGuards(redis);
        return attemptLogin(T_RD, PASSWORD, null);
    }

    private void passwordChangedDaysAgo(int days) {
        jdbc.update("UPDATE sys_user SET pwd_update_time = DATE_SUB(NOW(), INTERVAL ? DAY), pwd_reset_flag = '0' WHERE user_id = ?",
                days, id(T_RD));
    }

    private void setExpireDays(String value) {
        jdbc.update("UPDATE sys_config SET config_value = ? WHERE config_key = ?", value, KEY);
        redis.delete(CacheKeys.config(KEY));
    }

    private Map<String, Object> configBody(String value) {
        Long configId = jdbc.queryForObject("SELECT config_id FROM sys_config WHERE config_key = ?", Long.class, KEY);
        Map<String, Object> body = new HashMap<>();
        body.put("configId", configId);
        body.put("configValue", value);
        return body;
    }
}

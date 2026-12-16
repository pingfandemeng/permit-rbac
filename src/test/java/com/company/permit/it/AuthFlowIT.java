package com.company.permit.it;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.company.permit.it.ItFixtures.PASSWORD;
import static com.company.permit.it.ItFixtures.T_RD;
import static com.company.permit.it.ItFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 登录链路：验证码一次性、账号枚举防护、失败锁定、停用账号、IP 频控。
 */
class AuthFlowIT extends AbstractApiIT {

    @AfterEach
    void restore() {
        jdbc.update("UPDATE sys_user SET lock_status = '0', lock_time = NULL, status = '0' WHERE user_id = ?", id(T_RD));
        ItFixtures.clearLoginGuards(redis);
    }

    @Test
    void publicKeyIsAvailableWithoutLogin() {
        Resp resp = get(null, "/api/auth/publicKey");
        assertOk(resp);
        assertTrue(resp.data().path("publicKey").asText().contains("BEGIN PUBLIC KEY"), resp.toString());
    }

    @Test
    void aCorrectLoginReturnsATokenAndDoesNotAskForAPasswordChange() {
        ItFixtures.clearLoginGuards(redis);
        Resp resp = attemptLogin(T_RD, PASSWORD, null);
        assertOk(resp);
        assertFalse(resp.data().path("token").asText().isEmpty());
        assertFalse(resp.data().path("pwdResetRequired").asBoolean());
    }

    @Test
    void aWrongCaptchaIsRejectedBeforeThePasswordIsChecked() {
        ItFixtures.clearLoginGuards(redis);
        assertFail(attemptLogin(T_RD, PASSWORD, "zzzz"), 200, "A02001");
        assertEquals(null, redis.opsForValue().get("pwd:retry:" + T_RD), "验证码错误不应计入密码失败次数");
    }

    @Test
    void aCaptchaCanOnlyBeUsedOnce() {
        ItFixtures.clearLoginGuards(redis);
        String key = newCaptchaKey();
        String answer = captchaAnswer(key);
        assertNotNull(answer);

        assertFail(loginWithCaptcha(T_RD, "wrong-password", key, answer), 401, "A01006");
        assertFail(loginWithCaptcha(T_RD, PASSWORD, key, answer), 200, "A02002");
    }

    @Test
    void anUnknownCaptchaKeyIsRejected() {
        ItFixtures.clearLoginGuards(redis);
        assertFail(loginWithCaptcha(T_RD, PASSWORD, "no-such-key", "abcd"), 200, "A02002");
    }

    @Test
    void unknownUsersAndWrongPasswordsAreIndistinguishable() {
        ItFixtures.clearLoginGuards(redis);
        Resp wrongPassword = attemptLogin(T_RD, "wrong-password", null);
        Resp unknownUser = attemptLogin("nobody_here", "wrong-password", null);
        assertFail(wrongPassword, 401, "A01006");
        assertFail(unknownUser, 401, "A01006");
        assertEquals(wrongPassword.body.path("msg").asText(), unknownUser.body.path("msg").asText());
    }

    @Test
    void repeatedWrongPasswordsLockTheAccountEvenForTheCorrectPassword() {
        ItFixtures.clearLoginGuards(redis);
        for (int i = 0; i < 5; i++) {
            assertFail(attemptLogin(T_RD, "wrong-" + i, null), 401, "A01006");
        }
        assertEquals("1", jdbc.queryForObject("SELECT lock_status FROM sys_user WHERE user_id = ?", String.class, id(T_RD)));

        Resp locked = attemptLogin(T_RD, PASSWORD, null);
        assertFail(locked, 401, "A01005");
        assertTrue(locked.body.path("msg").asText().contains("分钟"), locked.toString());
    }

    @Test
    void aSuccessfulLoginClearsThePreviousFailures() {
        ItFixtures.clearLoginGuards(redis);
        for (int i = 0; i < 3; i++) {
            assertFail(attemptLogin(T_RD, "wrong-" + i, null), 401, "A01006");
        }
        assertOk(attemptLogin(T_RD, PASSWORD, null));
        for (int i = 0; i < 3; i++) {
            assertFail(attemptLogin(T_RD, "wrong-" + i, null), 401, "A01006");
        }
        assertEquals("0", jdbc.queryForObject("SELECT lock_status FROM sys_user WHERE user_id = ?", String.class, id(T_RD)));
    }

    @Test
    void aDisabledAccountCannotLogInButDoesNotRevealItToWrongPasswords() {
        ItFixtures.clearLoginGuards(redis);
        jdbc.update("UPDATE sys_user SET status = '1' WHERE user_id = ?", id(T_RD));
        assertFail(attemptLogin(T_RD, "wrong-password", null), 401, "A01006");
        assertFail(attemptLogin(T_RD, PASSWORD, null), 401, "A01004");
    }

    @Test
    void loginAttemptsFromOneIpAreThrottled() {
        ItFixtures.clearLoginGuards(redis);
        Resp last = null;
        for (int i = 0; i < 12; i++) {
            last = attemptLogin("nobody_here", "x", "zzzz");
        }
        assertFail(last, 200, "A01008");
    }
}

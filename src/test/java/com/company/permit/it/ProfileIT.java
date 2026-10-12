package com.company.permit.it;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;

import java.util.HashMap;
import java.util.Map;

import static com.company.permit.it.ItFixtures.IT_CUSTOM;
import static com.company.permit.it.ItFixtures.IT_DEPT;
import static com.company.permit.it.ItFixtures.IT_NONE;
import static com.company.permit.it.ItFixtures.IT_SELF;
import static com.company.permit.it.ItFixtures.PASSWORD;
import static com.company.permit.it.ItFixtures.T_RD;
import static com.company.permit.it.ItFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 个人中心：用户改自己的资料和密码，不受数据权限范围影响（自己的记录可能不在自己的数据范围内）。
 */
class ProfileIT extends AbstractApiIT {

    @AfterEach
    void restore() {
        jdbc.update("UPDATE sys_user SET password = (SELECT p FROM (SELECT password AS p FROM sys_user WHERE user_id = 9101) t), "
                + "nickname = username, phone = '', pwd_reset_flag = '0' WHERE user_id IN (9101, 9104, 9106, 9201)");
        ItFixtures.clearRedis(redis);
    }

    /**
     * it_self：范围「仅本人」按 create_by 过滤，而账号由管理员创建；it_custom：范围是其它部门；
     * it_none / t_rd：没有任何数据范围；it_dept：自己的记录在范围内（对照组）。
     */
    @ParameterizedTest
    @ValueSource(strings = {IT_SELF, IT_CUSTOM, IT_NONE, T_RD, IT_DEPT})
    void anyUserCanChangeTheirOwnPasswordRegardlessOfTheirDataScope(String username) {
        String before = passwordHashOf(id(username));
        String token = login(username, PASSWORD);

        Map<String, Object> body = new HashMap<>();
        body.put("oldPassword", PASSWORD);
        body.put("newPassword", "Changed@123456");
        body.put("confirmPassword", "Changed@123456");
        assertOk(callWithToken(HttpMethod.PUT, "/api/system/profile/password", token, body));

        assertNotEquals(before, passwordHashOf(id(username)), "密码应已写入数据库");
        ItFixtures.clearLoginGuards(redis);
        assertOk(attemptLogin(username, "Changed@123456", null));
        ItFixtures.clearLoginGuards(redis);
        assertFalse("200".equals(attemptLogin(username, PASSWORD, null).code()), "旧密码不应再可用");
        jdbc.update("UPDATE sys_user SET password = ? WHERE user_id = ?", before, id(username));
    }

    @ParameterizedTest
    @ValueSource(strings = {IT_SELF, IT_CUSTOM, IT_NONE, T_RD})
    void anyUserCanUpdateTheirOwnProfileRegardlessOfTheirDataScope(String username) {
        Map<String, Object> body = new HashMap<>();
        body.put("nickname", "新昵称");
        body.put("phone", "13800138000");
        body.put("email", "me@example.com");
        assertOk(put(username, "/api/system/profile", body));

        Map<String, Object> row = jdbc.queryForMap("SELECT nickname, phone, email FROM sys_user WHERE user_id = ?", id(username));
        assertEquals("新昵称", row.get("nickname"));
        assertEquals("13800138000", row.get("phone"));
        assertEquals("me@example.com", row.get("email"));
    }

    @Test
    void aWrongOldPasswordLeavesThePasswordUntouched() {
        String before = passwordHashOf(id(IT_SELF));
        Map<String, Object> body = new HashMap<>();
        body.put("oldPassword", "not-my-password");
        body.put("newPassword", "Changed@123456");
        body.put("confirmPassword", "Changed@123456");
        assertFail(put(IT_SELF, "/api/system/profile/password", body), 200, "C01003");
        assertEquals(before, passwordHashOf(id(IT_SELF)));
    }
}

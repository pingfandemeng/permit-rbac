package com.company.permit.it;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.alibaba.excel.EasyExcel;
import com.company.permit.system.user.excel.UserImportRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.permit.it.ItFixtures.IT_ALL;
import static com.company.permit.it.ItFixtures.IT_DEPT;
import static com.company.permit.it.ItFixtures.IT_DEPT_CHILD;
import static com.company.permit.it.ItFixtures.IT_NONE;
import static com.company.permit.it.ItFixtures.IT_SELF;
import static com.company.permit.it.ItFixtures.ROLE_ALL;
import static com.company.permit.it.ItFixtures.ROLE_DEPT;
import static com.company.permit.it.ItFixtures.ROLE_NONE;
import static com.company.permit.it.ItFixtures.T_MKT_BY_SELF;
import static com.company.permit.it.ItFixtures.T_RD;
import static com.company.permit.it.ItFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 垂直越权与认证边界：未登录 401、无权限 403（逐接口扫描）、角色提权、令牌在权限变更后立即失效、请求体批量赋值。
 */
class PrivilegeEscalationIT extends AbstractApiIT {

    private static final Set<String> PUBLIC_PATHS = new HashSet<>(Arrays.asList(
            "/api/auth/login", "/api/auth/captcha", "/api/auth/publicKey"));

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @AfterEach
    void restoreMutatedData() {
        jdbc.update("DELETE FROM sys_user_role WHERE user_id IN (9201, 9202, 9203, 9204, 9205) "
                + "OR role_id IN (SELECT role_id FROM sys_role WHERE role_key LIKE 'x\\_%')");
        jdbc.update("DELETE FROM sys_role_menu WHERE role_id IN (SELECT role_id FROM sys_role WHERE role_key LIKE 'x\\_%')");
        jdbc.update("DELETE FROM sys_role_dept WHERE role_id IN (SELECT role_id FROM sys_role WHERE role_key LIKE 'x\\_%')");
        jdbc.update("DELETE FROM sys_role WHERE role_key LIKE 'x\\_%'");
        jdbc.update("DELETE FROM sys_role_menu WHERE role_id = ?", ROLE_NONE);
        jdbc.update("UPDATE sys_role SET data_scope = '4', dept_admin_flag = '0', role_name = role_key WHERE role_id = ?", ROLE_NONE);
        jdbc.update("UPDATE sys_role SET role_name = role_key WHERE role_id = ?", ROLE_ALL);
        jdbc.update("DELETE FROM sys_user_role WHERE user_id > 9205");
        jdbc.update("DELETE FROM sys_user_role WHERE user_id = 9106");
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (9106, ?)", ROLE_NONE);
        jdbc.update("DELETE FROM sys_user WHERE user_id > 9205");
        jdbc.update("UPDATE sys_user SET status = '0', del_flag = '0', "
                + "password = (SELECT p FROM (SELECT password AS p FROM sys_user WHERE user_id = 9101) t) WHERE user_id = 9201");
        ItFixtures.clearRedis(redis);
    }

    // ---------------------------------------------------------------- 认证边界

    @Test
    void everyApiEndpointRejectsAnonymousRequests() {
        List<Endpoint> endpoints = endpoints();
        assertTrue(endpoints.size() >= 40, "扫描到的接口数量异常: " + endpoints.size());
        List<String> leaks = new ArrayList<>();
        for (Endpoint endpoint : endpoints) {
            Resp resp = callWithToken(endpoint.method, endpoint.uri, null, null);
            if (resp.status != 401 || !"A01001".equals(resp.code())) {
                leaks.add(endpoint + " -> " + resp);
            }
        }
        assertEquals(Collections.<String>emptyList(), leaks);
    }

    @Test
    void forgedOrMalformedTokensAreRejected() {
        for (String token : Arrays.asList("forged-token", "00000000-0000-0000-0000-000000000000", "' OR '1'='1")) {
            assertFail(callWithToken(HttpMethod.GET, "/api/system/user", token, null), 401, "A01001");
            assertFail(callWithToken(HttpMethod.GET, "/api/auth/info", token, null), 401, "A01001");
        }
    }

    @Test
    void aLoggedOutTokenCannotBeReused() {
        String token = login(T_RD, ItFixtures.PASSWORD);
        assertOk(callWithToken(HttpMethod.GET, "/api/auth/info", token, null));
        assertOk(callWithToken(HttpMethod.POST, "/api/auth/logout", token, null));
        assertFail(callWithToken(HttpMethod.GET, "/api/auth/info", token, null), 401, "A01001");
    }

    @Test
    void everyGuardedEndpointRejectsOperatorsWithoutTheRequiredPermission() {
        List<Endpoint> guarded = new ArrayList<>();
        for (Endpoint endpoint : endpoints()) {
            if (endpoint.permission != null) {
                guarded.add(endpoint);
            }
        }
        assertTrue(guarded.size() >= 40, "带权限注解的接口数量异常: " + guarded.size());

        List<String> leaks = new ArrayList<>();
        int denied = 0;
        for (String operator : Arrays.asList(IT_NONE, IT_SELF, IT_DEPT, IT_DEPT_CHILD, IT_ALL)) {
            Set<String> owned = permissionsOf(operator);
            assertFalse(owned.contains("*:*:*"), operator + " 不应持有通配权限");
            for (Endpoint endpoint : guarded) {
                if (owned.contains(endpoint.permission)) {
                    continue;
                }
                denied++;
                Resp resp = call(endpoint.method, endpoint.uri, operator, null);
                if (resp.status != 403 || !"A01003".equals(resp.code())) {
                    leaks.add(operator + " " + endpoint + " 需要 " + endpoint.permission + " -> " + resp);
                }
            }
        }
        assertTrue(denied > 150, "拒绝路径的覆盖量异常: " + denied);
        assertEquals(Collections.<String>emptyList(), leaks);
    }

    @Test
    void managementEndpointsOfOtherModulesAreClosedToUserManagers() {
        for (String uri : Arrays.asList("/api/system/role", "/api/system/menu", "/api/system/app", "/api/system/config",
                "/api/monitor/loginlog", "/api/monitor/operlog", "/api/monitor/online", "/api/monitor/server")) {
            assertFail(get(IT_DEPT, uri), 403, "A01003");
            if (!uri.equals("/api/system/role")) {
                assertFail(get(IT_ALL, uri), 403, "A01003");
            }
        }
    }

    // ---------------------------------------------------------------- 角色提权

    @Test
    void anOperatorWithoutTheWildcardCannotCreateAnAllScopeRole() {
        Map<String, Object> body = roleBody("x_all", "1");
        assertFail(post(IT_ALL, "/api/system/role", body), 403, "B02005");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_role WHERE role_key = 'x_all'", Integer.class));

        assertOk(post("admin", "/api/system/role", body));
        assertEquals("1", jdbc.queryForObject("SELECT data_scope FROM sys_role WHERE role_key = 'x_all'", String.class));
    }

    @Test
    void anOperatorWithoutTheWildcardCannotRaiseARoleToAllScope() {
        Map<String, Object> edit = roleEditBody(ROLE_NONE, "1", null);
        assertFail(put(IT_ALL, "/api/system/role", edit), 403, "B02005");
        assertEquals("4", scopeOf(ROLE_NONE));

        assertFail(put(IT_ALL, "/api/system/role/" + ROLE_NONE + "/dataScope", scopeBody("1")), 403, "B02005");
        assertEquals("4", scopeOf(ROLE_NONE));

        assertOk(put(IT_ALL, "/api/system/role/" + ROLE_NONE + "/dataScope", scopeBody("3")));
        assertEquals("3", scopeOf(ROLE_NONE));
    }

    @Test
    void anOperatorMayEditARoleThatAlreadyHasAllScopeWithoutChangingIt() {
        Map<String, Object> edit = roleEditBody(ROLE_ALL, "1", null);
        edit.put("roleName", "it_all-renamed");
        assertOk(put(IT_ALL, "/api/system/role", edit));
        assertEquals("it_all-renamed", jdbc.queryForObject("SELECT role_name FROM sys_role WHERE role_id = ?", String.class, ROLE_ALL));
        assertEquals("1", scopeOf(ROLE_ALL));
    }

    @Test
    void onlyTheSuperAdminMayToggleTheDeptAdminFlag() {
        Map<String, Object> create = roleBody("x_dept_admin", null);
        create.put("deptAdminFlag", "1");
        assertFail(post(IT_ALL, "/api/system/role", create), 403, "B02006");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_role WHERE role_key = 'x_dept_admin'", Integer.class));

        assertFail(put(IT_ALL, "/api/system/role", roleEditBody(ROLE_NONE, null, "1")), 403, "B02006");
        assertEquals("0", jdbc.queryForObject("SELECT dept_admin_flag FROM sys_role WHERE role_id = ?", String.class, ROLE_NONE));

        assertOk(post("admin", "/api/system/role", create));
        assertEquals("1", jdbc.queryForObject("SELECT dept_admin_flag FROM sys_role WHERE role_key = 'x_dept_admin'", String.class));
        assertEquals("2", jdbc.queryForObject("SELECT data_scope FROM sys_role WHERE role_key = 'x_dept_admin'", String.class));
    }

    @Test
    void sendingTheCurrentDeptAdminFlagIsNotAChange() {
        Map<String, Object> create = roleBody("x_plain", null);
        create.put("deptAdminFlag", "0");
        assertOk(post(IT_ALL, "/api/system/role", create));
        assertEquals("0", jdbc.queryForObject("SELECT dept_admin_flag FROM sys_role WHERE role_key = 'x_plain'", String.class));

        assertOk(put(IT_ALL, "/api/system/role", roleEditBody(ROLE_NONE, null, "0")));
    }

    @Test
    void aDeptAdminRoleKeepsItsLockedScope() {
        Map<String, Object> create = roleBody("x_dept_admin", null);
        create.put("deptAdminFlag", "1");
        assertOk(post("admin", "/api/system/role", create));
        Long roleId = jdbc.queryForObject("SELECT role_id FROM sys_role WHERE role_key = 'x_dept_admin'", Long.class);

        assertFail(put("admin", "/api/system/role/" + roleId + "/dataScope", scopeBody("3")), 200, "B02007");
        assertEquals("2", scopeOf(roleId));
    }

    @Test
    void theBuiltInSuperAdminRoleCannotBeAssignedByAnOrdinaryOperator() {
        long target = id(T_RD);
        Map<String, Object> assign = new HashMap<>();
        assign.put("userId", target);
        assign.put("roleIds", Collections.singletonList(1L));
        assertFail(put(IT_DEPT, "/api/system/user/" + target + "/roles", assign), 403, "A01003");

        Map<String, Object> create = new HashMap<>();
        create.put("username", "x_super");
        create.put("nickname", "x");
        create.put("deptId", 101);
        create.put("roleIds", Collections.singletonList(1L));
        assertFail(post(IT_DEPT, "/api/system/user", create), 403, "A01003");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = 'x_super'", Integer.class));

        Map<String, Object> batch = new HashMap<>();
        batch.put("userIds", Collections.singletonList(target));
        batch.put("roleIds", Collections.singletonList(1L));
        Resp resp = put(IT_DEPT, "/api/system/user/batchRoles", batch);
        assertOk(resp);
        assertEquals(0, resp.data().asInt());
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id = ?", Integer.class, target));
    }

    @Test
    void roleOptionsHideRolesTheOperatorCannotAssign() {
        Resp dept = get(IT_DEPT, "/api/system/role/options");
        assertOk(dept);
        assertFalse(roleKeys(dept).contains("admin"), dept.toString());
        assertFalse(roleKeys(dept).contains("sysAdmin"), dept.toString());
        assertFalse(roleKeys(dept).contains(IT_ALL), dept.toString());
        assertTrue(roleKeys(dept).contains("common"), dept.toString());
        assertTrue(roleKeys(dept).contains("deptAdmin"), dept.toString());
        assertTrue(roleKeys(dept).contains(IT_DEPT), dept.toString());

        Resp all = get(IT_ALL, "/api/system/role/options");
        assertOk(all);
        assertTrue(roleKeys(all).contains(IT_ALL), all.toString());
        assertFalse(roleKeys(all).contains("sysAdmin"), all.toString());
        assertFalse(roleKeys(all).contains("admin"), all.toString());

        Resp superAdmin = get("admin", "/api/system/role/options");
        assertOk(superAdmin);
        assertTrue(roleKeys(superAdmin).contains("admin"), superAdmin.toString());
        assertTrue(roleKeys(superAdmin).contains("sysAdmin"), superAdmin.toString());
    }

    @Test
    void anOperatorCannotAssignARoleWithPermissionsTheyDoNotHold() {
        long target = id(T_RD);
        assertFail(put(IT_DEPT, "/api/system/user/" + target + "/roles", roleIds(target, 2L)), 403, "B02009");
        assertFail(put(IT_SELF, "/api/system/user/" + id(T_MKT_BY_SELF) + "/roles", roleIds(id(T_MKT_BY_SELF), ROLE_DEPT)), 403, "B02009");

        Map<String, Object> create = new HashMap<>();
        create.put("username", "x_ceiling");
        create.put("nickname", "x");
        create.put("deptId", 101);
        create.put("roleIds", Collections.singletonList(2L));
        assertFail(post(IT_DEPT, "/api/system/user", create), 403, "B02009");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = 'x_ceiling'", Integer.class));

        Map<String, Object> batch = new HashMap<>();
        batch.put("userIds", Collections.singletonList(target));
        batch.put("roleIds", Collections.singletonList(2L));
        Resp resp = put(IT_DEPT, "/api/system/user/batchRoles", batch);
        assertOk(resp);
        assertEquals(0, resp.data().asInt());
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id = ?", Integer.class, target));
    }

    @Test
    void anOperatorCanAssignARoleWhosePermissionsAreWithinTheirOwn() {
        long target = id(T_RD);
        assertOk(put(IT_DEPT, "/api/system/user/" + target + "/roles", roleIds(target, ROLE_DEPT)));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = ? AND role_id = ?", Integer.class, target, ROLE_DEPT));

        assertOk(put(IT_ALL, "/api/system/user/" + target + "/roles", roleIds(target, ROLE_ALL)));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = ? AND role_id = ?", Integer.class, target, ROLE_ALL));

        assertOk(put("admin", "/api/system/user/" + target + "/roles", roleIds(target, 2L)));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = ? AND role_id = 2", Integer.class, target));
    }

    @Test
    void anOperatorWithoutAllDataCannotAssignAnAllDataRoleEvenWhenPermissionsMatch() {
        Map<String, Object> create = roleBody("x_all_users", "1");
        Resp created = post("admin", "/api/system/role", create);
        assertOk(created);
        long roleId = created.data().asLong();
        assertOk(put("admin", "/api/system/role/" + roleId + "/menus",
                Collections.singletonMap("menuIds", Arrays.asList(100L, 1001L))));

        long target = id(T_RD);
        Resp denied = put(IT_DEPT, "/api/system/user/" + target + "/roles", roleIds(target, roleId));
        assertFail(denied, 403, "B02009");
        assertTrue(denied.body.path("msg").asText().contains("全部"), denied.toString());
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id = ?", Integer.class, target));

        assertOk(put(IT_ALL, "/api/system/user/" + target + "/roles", roleIds(target, roleId)));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = ? AND role_id = ?", Integer.class, target, roleId));
    }

    @Test
    void grantingMenusBeyondOnesOwnPermissionsIsRejectedAndCannotBeUsedToEscalate() {
        assertFail(put(IT_ALL, "/api/system/role/" + ROLE_NONE + "/menus",
                Collections.singletonMap("menuIds", Arrays.asList(102L, 1021L))), 403, "B02009");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ?", Integer.class, ROLE_NONE));

        assertOk(put(IT_ALL, "/api/system/role/" + ROLE_NONE + "/menus",
                Collections.singletonMap("menuIds", Arrays.asList(101L, 1011L))));
        assertFail(put(IT_DEPT, "/api/system/user/" + id(T_RD) + "/roles", roleIds(id(T_RD), ROLE_NONE)), 403, "B02009");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user_role WHERE user_id = ?", Integer.class, id(T_RD)));

        assertOk(put("admin", "/api/system/role/" + ROLE_NONE + "/menus",
                Collections.singletonMap("menuIds", Arrays.asList(102L, 1021L))));
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_role_menu WHERE role_id = ?", Integer.class, ROLE_NONE));
    }

    @Test
    void importRejectsARoleBeyondTheOperatorsPermissions() throws Exception {
        UserImportRow row = new UserImportRow();
        row.setUsername("x_imp_role");
        row.setNickname("x");
        row.setDeptKey("RD");
        row.setRoleKeys("sysAdmin");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, UserImportRow.class).sheet("用户").doWrite(Collections.singletonList(row));
        Resp resp = upload(IT_DEPT, "/api/system/user/import", out.toByteArray());
        assertEquals("B01005", resp.code(), resp.toString());
        assertTrue(resp.data().path("errors").toString().contains("超出自身权限"), resp.toString());
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username = 'x_imp_role'", Integer.class));
    }

    // ---------------------------------------------------------------- 令牌与权限变更

    @Test
    void disablingAUserEndsTheirLiveSession() {
        String token = login(T_RD, ItFixtures.PASSWORD);
        assertOk(callWithToken(HttpMethod.GET, "/api/auth/info", token, null));

        Map<String, Object> body = new HashMap<>();
        body.put("userId", id(T_RD));
        body.put("status", "1");
        assertOk(put(IT_DEPT_CHILD, "/api/system/user/" + id(T_RD) + "/status", body));

        assertFail(callWithToken(HttpMethod.GET, "/api/auth/info", token, null), 401, "A01001");
    }

    @Test
    void resettingAPasswordEndsTheTargetsLiveSession() {
        String token = login(T_RD, ItFixtures.PASSWORD);
        assertOk(callWithToken(HttpMethod.GET, "/api/auth/info", token, null));

        assertOk(put(IT_DEPT_CHILD, "/api/system/user/resetPwd", Collections.singletonMap("userId", id(T_RD))));

        assertFail(callWithToken(HttpMethod.GET, "/api/auth/info", token, null), 401, "A01001");
    }

    @Test
    void deletingAUserEndsTheirLiveSession() {
        String token = login(T_RD, ItFixtures.PASSWORD);
        assertOk(delete(IT_DEPT_CHILD, "/api/system/user/" + id(T_RD)));
        assertFail(callWithToken(HttpMethod.GET, "/api/auth/info", token, null), 401, "A01001");
    }

    @Test
    void grantingAndRevokingMenusTakesEffectImmediately() {
        assertFail(get(IT_NONE, "/api/system/user"), 403, "A01003");

        assertOk(put("admin", "/api/system/role/" + ROLE_NONE + "/menus",
                Collections.singletonMap("menuIds", Arrays.asList(100L, 1001L))));
        assertOk(get(IT_NONE, "/api/system/user"));

        assertOk(put("admin", "/api/system/role/" + ROLE_NONE + "/menus",
                Collections.singletonMap("menuIds", Collections.singletonList(103L))));
        assertFail(get(IT_NONE, "/api/system/user"), 403, "A01003");
    }

    @Test
    void unassigningARoleRevokesItsPermissionsImmediately() {
        assertOk(put("admin", "/api/system/role/" + ROLE_NONE + "/menus",
                Collections.singletonMap("menuIds", Arrays.asList(100L, 1001L))));
        assertOk(get(IT_NONE, "/api/system/user"));

        assertOk(post("admin", "/api/system/role", roleBody("x_blank", "4")));
        Long blank = jdbc.queryForObject("SELECT role_id FROM sys_role WHERE role_key = 'x_blank'", Long.class);
        long operator = id(IT_NONE);
        Map<String, Object> body = new HashMap<>();
        body.put("userId", operator);
        body.put("roleIds", Collections.singletonList(blank));
        assertOk(put("admin", "/api/system/user/" + operator + "/roles", body));
        assertFail(get(IT_NONE, "/api/system/user"), 403, "A01003");
    }

    // ---------------------------------------------------------------- 请求体批量赋值

    @Test
    void unknownBodyPropertiesCannotOverwriteProtectedUserColumns() {
        long target = id(T_RD);
        String hashBefore = passwordHashOf(target);

        Map<String, Object> body = userBody(T_RD, 101, versionOf(T_RD));
        body.put("password", "Hacked@123456");
        body.put("status", "1");
        body.put("delFlag", "2");
        body.put("createBy", "1");
        body.put("lockStatus", "1");
        assertOk(put(IT_DEPT_CHILD, "/api/system/user", body));

        assertEquals(hashBefore, passwordHashOf(target));
        assertEquals("0", jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id = ?", String.class, target));
        assertEquals("0", jdbc.queryForObject("SELECT del_flag FROM sys_user WHERE user_id = ?", String.class, target));
        assertEquals("0", jdbc.queryForObject("SELECT lock_status FROM sys_user WHERE user_id = ?", String.class, target));
        assertEquals("1", jdbc.queryForObject("SELECT create_by FROM sys_user WHERE user_id = ?", String.class, target));
    }

    @Test
    void createdUsersAlwaysGetTheInitialPasswordWithoutBeingForcedToChangeIt() {
        Map<String, Object> body = new HashMap<>();
        body.put("username", "x_mass");
        body.put("nickname", "x");
        body.put("deptId", 101);
        body.put("password", "Hacked@123456");
        body.put("status", "1");
        body.put("pwdResetFlag", "1");
        assertOk(post(IT_DEPT, "/api/system/user", body));

        Map<String, Object> row = jdbc.queryForMap("SELECT password, status, pwd_reset_flag FROM sys_user WHERE username = 'x_mass'");
        assertFalse(new BCryptPasswordEncoder().matches("Hacked@123456", String.valueOf(row.get("password"))));
        assertEquals("0", String.valueOf(row.get("status")));
        assertEquals("0", String.valueOf(row.get("pwd_reset_flag")));
    }

    @Test
    void builtinAdminRoleCannotBeDowngradedByANormalOperator() {
        assertFail(put(IT_ALL, "/api/system/role", roleEditBody(1L, "3", "0")), 403, "A01003");
        assertFail(put(IT_ALL, "/api/system/role/1/dataScope", scopeBody("3")), 403, "A01003");
        assertFail(put(IT_ALL, "/api/system/role/1/menus",
                Collections.singletonMap("menuIds", Collections.singletonList(101L))), 403, "A01003");
        assertFail(put("admin", "/api/system/role/1/dataScope", scopeBody("3")), 403, "B02009");
        assertEquals("1", scopeOf(1L));
    }

    // ---------------------------------------------------------------- helpers

    private Set<String> permissionsOf(String username) {
        List<String> perms = jdbc.queryForList(
                "SELECT DISTINCT m.perms FROM sys_user_role ur "
                        + "JOIN sys_role r ON r.role_id = ur.role_id AND r.status = '0' AND r.del_flag = '0' "
                        + "JOIN sys_role_menu rm ON rm.role_id = r.role_id "
                        + "JOIN sys_menu m ON m.menu_id = rm.menu_id AND m.perms IS NOT NULL AND m.perms <> '' "
                        + "WHERE ur.user_id = ?", String.class, id(username));
        return new HashSet<>(perms);
    }

    private String scopeOf(long roleId) {
        return jdbc.queryForObject("SELECT data_scope FROM sys_role WHERE role_id = ?", String.class, roleId);
    }

    private static Set<String> roleKeys(Resp resp) {
        Set<String> keys = new HashSet<>();
        resp.data().forEach(node -> keys.add(node.path("roleKey").asText()));
        return keys;
    }

    private Map<String, Object> roleIds(long userId, long roleId) {
        Map<String, Object> body = new HashMap<>();
        body.put("userId", userId);
        body.put("roleIds", Collections.singletonList(roleId));
        return body;
    }

    private Map<String, Object> roleBody(String key, String dataScope) {
        Map<String, Object> body = new HashMap<>();
        body.put("roleName", key);
        body.put("roleKey", key);
        if (dataScope != null) {
            body.put("dataScope", dataScope);
        }
        return body;
    }

    private Map<String, Object> roleEditBody(long roleId, String dataScope, String deptAdminFlag) {
        Map<String, Object> body = new HashMap<>();
        body.put("roleId", roleId);
        body.put("roleName", jdbc.queryForObject("SELECT role_name FROM sys_role WHERE role_id = ?", String.class, roleId));
        body.put("version", jdbc.queryForObject("SELECT version FROM sys_role WHERE role_id = ?", Integer.class, roleId));
        if (dataScope != null) {
            body.put("dataScope", dataScope);
        }
        if (deptAdminFlag != null) {
            body.put("deptAdminFlag", deptAdminFlag);
        }
        return body;
    }

    private Map<String, Object> scopeBody(String dataScope) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("dataScope", dataScope);
        return body;
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> result = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            RequestMappingInfo info = entry.getKey();
            HandlerMethod handler = entry.getValue();
            Set<String> patterns = info.getPathPatternsCondition() != null
                    ? info.getPathPatternsCondition().getPatternValues()
                    : info.getPatternsCondition().getPatterns();
            Set<org.springframework.web.bind.annotation.RequestMethod> methods = info.getMethodsCondition().getMethods();
            HttpMethod method = methods.isEmpty() ? HttpMethod.GET : HttpMethod.resolve(methods.iterator().next().name());
            SaCheckPermission check = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), SaCheckPermission.class);
            if (check == null) {
                check = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), SaCheckPermission.class);
            }
            for (String pattern : patterns) {
                if (!pattern.startsWith("/api/") || pattern.contains("*") || PUBLIC_PATHS.contains(pattern)
                        || "/api/auth/check".equals(pattern)) {
                    continue;
                }
                String permission = check == null || check.value().length == 0 ? null : check.value()[0];
                result.add(new Endpoint(method, pattern.replaceAll("\\{[^}]+}", "1"), permission));
            }
        }
        result.sort((a, b) -> (a.uri + a.method).compareTo(b.uri + b.method));
        return result;
    }

    private static final class Endpoint {
        final HttpMethod method;
        final String uri;
        final String permission;

        Endpoint(HttpMethod method, String uri, String permission) {
            this.method = method;
            this.uri = uri;
            this.permission = permission;
        }

        @Override
        public String toString() {
            return method + " " + uri;
        }
    }
}

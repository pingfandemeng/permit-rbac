package com.company.permit.it;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.event.AnalysisEventListener;
import com.company.permit.system.user.excel.UserExportRow;
import com.company.permit.system.user.excel.UserImportRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static com.company.permit.it.ItFixtures.DEPT_MKT;
import static com.company.permit.it.ItFixtures.DEPT_RD;
import static com.company.permit.it.ItFixtures.IT_ALL;
import static com.company.permit.it.ItFixtures.IT_CUSTOM;
import static com.company.permit.it.ItFixtures.IT_DEPT;
import static com.company.permit.it.ItFixtures.IT_DEPT_CHILD;
import static com.company.permit.it.ItFixtures.IT_MULTI;
import static com.company.permit.it.ItFixtures.IT_NONE;
import static com.company.permit.it.ItFixtures.IT_SELF;
import static com.company.permit.it.ItFixtures.IT_SYS;
import static com.company.permit.it.ItFixtures.T_MKT;
import static com.company.permit.it.ItFixtures.T_MKT_BY_SELF;
import static com.company.permit.it.ItFixtures.T_RD;
import static com.company.permit.it.ItFixtures.T_RD01;
import static com.company.permit.it.ItFixtures.T_ROOT;
import static com.company.permit.it.ItFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据权限隔离：列表可见范围、按 ID 的读写越权（水平越权）、批量与导入导出。
 */
class DataScopeIT extends AbstractApiIT {

    @BeforeAll
    void warmUpTokens() {
        for (String user : Arrays.asList(IT_SELF, IT_DEPT, IT_DEPT_CHILD, IT_CUSTOM, IT_ALL, IT_MULTI)) {
            tokenOf(user);
        }
    }

    @AfterEach
    void restoreMutatedData() {
        jdbc.update("UPDATE sys_dept SET parent_id = 101, ancestors = '0,100,101' WHERE dept_id = 103");
        jdbc.update("UPDATE sys_user SET status = '0', del_flag = '0', dept_id = CASE user_id "
                + "WHEN 9201 THEN 101 WHEN 9202 THEN 103 WHEN 9203 THEN 102 ELSE dept_id END "
                + "WHERE user_id IN (9201, 9202, 9203)");
        jdbc.update("DELETE FROM sys_user WHERE user_id > 9205");
    }

    @Test
    void selfScopeSeesOnlyRowsCreatedByTheOperator() {
        assertEquals(names(T_MKT_BY_SELF), visibleFixtureUsers(IT_SELF));
    }

    @Test
    void deptScopeSeesOnlyTheOperatorsOwnDepartment() {
        assertEquals(names(IT_SELF, IT_DEPT, IT_DEPT_CHILD, IT_CUSTOM, IT_NONE, T_RD), visibleFixtureUsers(IT_DEPT));
    }

    @Test
    void deptAndChildScopeIncludesDescendantDepartments() {
        assertEquals(names(IT_SELF, IT_DEPT, IT_DEPT_CHILD, IT_CUSTOM, IT_NONE, T_RD, T_RD01, IT_MULTI),
                visibleFixtureUsers(IT_DEPT_CHILD));
    }

    @Test
    void customScopeSeesOnlyConfiguredDepartments() {
        assertEquals(names(T_MKT, T_MKT_BY_SELF), visibleFixtureUsers(IT_CUSTOM));
    }

    @Test
    void multipleRolesUnionTheirScopes() {
        assertEquals(names(T_RD01, IT_MULTI, T_MKT, T_MKT_BY_SELF), visibleFixtureUsers(IT_MULTI));
    }

    @Test
    void allScopeSeesEveryFixtureUser() {
        assertEquals(new TreeSet<>(ItFixtures.fixtureUsernames()), visibleFixtureUsers(IT_ALL));
    }

    @Test
    void deptFilterCannotWidenTheScope() {
        assertEquals(Collections.<String>emptySet(), visibleFixtureUsers(IT_DEPT, "&deptId=" + DEPT_MKT));
        assertEquals(visibleFixtureUsers(IT_DEPT), visibleFixtureUsers(IT_DEPT, "&deptId=100"));
    }

    @Test
    void otherFiltersAreIntersectedWithTheScope() {
        assertEquals(names(T_RD), visibleFixtureUsers(IT_DEPT, "&username=t_rd"));
        assertEquals(Collections.<String>emptySet(), visibleFixtureUsers(IT_DEPT, "&username=t_mkt"));
    }

    @Test
    void detailOutsideTheScopeIsForbidden() {
        assertOk(get(IT_DEPT, "/api/system/user/" + id(T_RD)));
        assertFail(get(IT_DEPT, "/api/system/user/" + id(T_MKT)), 403, "B06001");
        assertFail(get(IT_DEPT, "/api/system/user/" + id(T_RD01)), 403, "B06001");
        assertFail(get(IT_SELF, "/api/system/user/" + id(T_RD)), 403, "B06001");
        assertOk(get(IT_SELF, "/api/system/user/" + id(T_MKT_BY_SELF)));
    }

    @Test
    void writesOutsideTheScopeAreForbiddenAndLeaveDataUntouched() {
        long target = id(T_MKT);
        String hashBefore = passwordHashOf(target);
        int version = versionOf(T_MKT);

        assertFail(put(IT_DEPT, "/api/system/user", userBody(T_MKT, DEPT_RD, version)), 403, "B06001");
        assertFail(put(IT_DEPT, "/api/system/user/" + target + "/status", statusBody(target, "1")), 403, "B06001");
        assertFail(put(IT_DEPT, "/api/system/user/resetPwd", Collections.singletonMap("userId", target)), 403, "B06001");
        assertFail(delete(IT_DEPT, "/api/system/user/" + target), 403, "B06001");

        assertEquals(hashBefore, passwordHashOf(target));
        assertEquals("0", jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id = ?", String.class, target));
        assertEquals("0", jdbc.queryForObject("SELECT del_flag FROM sys_user WHERE user_id = ?", String.class, target));
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id = ?", Integer.class, target));
    }

    @Test
    void roleAssignmentOutsideTheScopeIsForbidden() {
        Map<String, Object> body = new HashMap<>();
        body.put("userId", id(T_MKT));
        body.put("roleIds", Collections.singletonList(4L));
        assertFail(put(IT_DEPT, "/api/system/user/" + id(T_MKT) + "/roles", body), 403, "B06001");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user_role WHERE user_id = ?", Integer.class, id(T_MKT)));
    }

    @Test
    void writesInsideTheScopeSucceed() {
        assertOk(put(IT_DEPT_CHILD, "/api/system/user", userBody(T_RD01, 103, versionOf(T_RD01))));
        assertEquals(T_RD01 + "-edited", jdbc.queryForObject("SELECT nickname FROM sys_user WHERE user_id = ?", String.class, id(T_RD01)));

        assertOk(put(IT_DEPT_CHILD, "/api/system/user/" + id(T_RD) + "/status", statusBody(id(T_RD), "1")));
        assertEquals("1", jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id = ?", String.class, id(T_RD)));
        assertOk(put(IT_DEPT_CHILD, "/api/system/user/" + id(T_RD) + "/status", statusBody(id(T_RD), "0")));

        String before = passwordHashOf(id(T_RD));
        assertOk(put(IT_DEPT_CHILD, "/api/system/user/resetPwd", Collections.singletonMap("userId", id(T_RD))));
        assertFalse(before.equals(passwordHashOf(id(T_RD))));
    }

    @Test
    void cannotMoveAUserIntoADepartmentOutsideTheScope() {
        assertFail(put(IT_DEPT, "/api/system/user", userBody(T_RD, DEPT_MKT, versionOf(T_RD))), 403, "B06001");
        assertEquals(Long.valueOf(DEPT_RD), jdbc.queryForObject("SELECT dept_id FROM sys_user WHERE user_id = ?", Long.class, id(T_RD)));
    }

    @Test
    void cannotCreateAUserInADepartmentOutsideTheScope() {
        Map<String, Object> body = new HashMap<>();
        body.put("username", "x_blocked");
        body.put("nickname", "x");
        body.put("deptId", DEPT_MKT);
        assertFail(post(IT_DEPT, "/api/system/user", body), 403, "B06001");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = 'x_blocked'", Integer.class));

        body.put("username", "x_allowed");
        body.put("deptId", DEPT_RD);
        assertOk(post(IT_DEPT, "/api/system/user", body));
        assertEquals(Integer.valueOf(1), jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username = 'x_allowed'", Integer.class));
    }

    @Test
    void batchOperationsSkipTargetsOutsideTheScope() {
        Map<String, Object> body = new HashMap<>();
        body.put("userIds", Arrays.asList(id(T_RD), id(T_MKT)));
        body.put("status", "1");
        Resp resp = put(IT_DEPT, "/api/system/user/batchStatus", body);
        assertOk(resp);
        assertEquals(1, resp.data().asInt());
        assertEquals("1", jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id = ?", String.class, id(T_RD)));
        assertEquals("0", jdbc.queryForObject("SELECT status FROM sys_user WHERE user_id = ?", String.class, id(T_MKT)));

        Resp deleted = post(IT_DEPT, "/api/system/user/batchDelete", Arrays.asList(id(T_MKT), id(T_RD01)));
        assertOk(deleted);
        assertEquals(0, deleted.data().asInt());
        assertEquals(Integer.valueOf(2), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE user_id IN (?, ?) AND del_flag = '0'", Integer.class, id(T_MKT), id(T_RD01)));
    }

    @Test
    void importRejectsTheWholeBatchWhenARowIsOutsideTheScope() throws Exception {
        UserImportRow inScope = importRow("x_imp_ok", "RD");
        UserImportRow outOfScope = importRow("x_imp_bad", "MKT");
        Resp resp = upload(IT_DEPT, "/api/system/user/import", workbook(Arrays.asList(inScope, outOfScope)));
        assertEquals("B01005", resp.code(), resp.toString());
        assertTrue(resp.data().path("errors").toString().contains("x_imp_bad") || resp.data().path("errors").size() > 0, resp.toString());
        assertEquals(Integer.valueOf(0), jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_user WHERE username IN ('x_imp_ok', 'x_imp_bad')", Integer.class));

        Resp ok = upload(IT_DEPT, "/api/system/user/import", workbook(Collections.singletonList(importRow("x_imp_ok", "RD"))));
        assertOk(ok);
        assertEquals(1, ok.data().path("successCount").asInt());
    }

    @Test
    void exportHonoursTheDataScope() throws Exception {
        Set<String> exported = new TreeSet<>();
        EasyExcel.read(new ByteArrayInputStream(download(IT_CUSTOM, "/api/system/user/export")), UserExportRow.class,
                new AnalysisEventListener<UserExportRow>() {
                    @Override
                    public void invoke(UserExportRow row, AnalysisContext context) {
                        exported.add(row.getUsername());
                    }

                    @Override
                    public void doAfterAllAnalysed(AnalysisContext context) {
                    }
                }).sheet().doRead();
        Set<String> fixtures = new TreeSet<>();
        for (String name : exported) {
            if (ItFixtures.fixtureUsernames().contains(name)) {
                fixtures.add(name);
            }
        }
        assertEquals(names(T_MKT, T_MKT_BY_SELF), fixtures);
        assertFalse(exported.contains("admin"));
    }

    @Test
    void departmentWritesRespectTheScope() {
        Map<String, Object> edit = deptBody(DEPT_MKT, 100, "市场部", "MKT");
        assertFail(put(IT_DEPT_CHILD, "/api/system/dept", edit), 403, "B06001");
        assertFail(delete(IT_DEPT_CHILD, "/api/system/dept/" + DEPT_MKT), 403, "B06001");

        Map<String, Object> child = new HashMap<>();
        child.put("parentId", DEPT_MKT);
        child.put("deptName", "市场一组");
        child.put("deptKey", "MKT01");
        assertFail(post(IT_DEPT_CHILD, "/api/system/dept", child), 403, "B06001");
        assertEquals(Integer.valueOf(0), jdbc.queryForObject("SELECT COUNT(*) FROM sys_dept WHERE dept_key = 'MKT01'", Integer.class));
    }

    @Test
    void cannotMoveAnInScopeDepartmentUnderAParentOutsideTheScope() {
        Map<String, Object> move = deptBody(103, DEPT_MKT, "研发一组", "RD01");
        assertFail(put(IT_DEPT_CHILD, "/api/system/dept", move), 403, "B06001");
        assertEquals(Long.valueOf(DEPT_RD), jdbc.queryForObject("SELECT parent_id FROM sys_dept WHERE dept_id = 103", Long.class));
    }

    @Test
    void editingAnInScopeDepartmentKeepingItsParentIsAllowed() {
        Map<String, Object> edit = deptBody(DEPT_RD, 100, "研发部", "RD");
        edit.put("remark", "it-edited");
        assertOk(put(IT_DEPT_CHILD, "/api/system/dept", edit));
        assertEquals("it-edited", jdbc.queryForObject("SELECT remark FROM sys_dept WHERE dept_id = ?", String.class, DEPT_RD));
        jdbc.update("UPDATE sys_dept SET remark = NULL WHERE dept_id = ?", DEPT_RD);
    }

    @Test
    void superAdminAccountCannotBeTakenOverByAScopedOperator() {
        long adminId = 1L;
        String hashBefore = passwordHashOf(adminId);
        Map<String, Object> reset = Collections.singletonMap("userId", adminId);
        assertFail(put(IT_SYS, "/api/system/user/resetPwd", reset), 200, "B01006");
        assertFail(put(IT_ALL, "/api/system/user/resetPwd", reset), 200, "B01006");
        assertEquals(hashBefore, passwordHashOf(adminId));

        Map<String, Object> edit = new HashMap<>();
        edit.put("userId", adminId);
        edit.put("nickname", "hijacked");
        edit.put("deptId", 100);
        edit.put("version", jdbc.queryForObject("SELECT version FROM sys_user WHERE user_id = 1", Integer.class));
        assertFail(put(IT_SYS, "/api/system/user", edit), 200, "B01006");
        assertEquals("超级管理员", jdbc.queryForObject("SELECT nickname FROM sys_user WHERE user_id = 1", String.class));

        Map<String, Object> roles = new HashMap<>();
        roles.put("userId", adminId);
        roles.put("roleIds", Arrays.asList(1L, 2L));
        assertFail(put(IT_SYS, "/api/system/user/1/roles", roles), 200, "B01006");
        assertFail(put(IT_SYS, "/api/system/user/1/status", statusBody(adminId, "1")), 200, "B01006");
        assertFail(delete(IT_SYS, "/api/system/user/1"), 200, "B01006");
    }

    @Test
    void anOperatorCannotDeleteOrDisableTheirOwnAccount() {
        assertFail(delete(IT_ALL, "/api/system/user/" + id(IT_ALL)), 200, "B01004");
        assertFail(put(IT_ALL, "/api/system/user/" + id(IT_ALL) + "/status", statusBody(id(IT_ALL), "1")), 200, "B01004");
    }

    @Test
    void anOperatorWithoutUserPermissionsCannotReachUserData() {
        assertFail(get(IT_NONE, "/api/system/user"), 403, "A01003");
        assertFail(get(IT_NONE, "/api/system/user/" + id(T_RD)), 403, "A01003");
    }

    private Map<String, Object> statusBody(long userId, String status) {
        Map<String, Object> body = new HashMap<>();
        body.put("userId", userId);
        body.put("status", status);
        return body;
    }

    private Map<String, Object> deptBody(long deptId, long parentId, String name, String key) {
        Map<String, Object> body = new HashMap<>();
        body.put("deptId", deptId);
        body.put("parentId", parentId);
        body.put("deptName", name);
        body.put("deptKey", key);
        body.put("version", jdbc.queryForObject("SELECT version FROM sys_dept WHERE dept_id = ?", Integer.class, deptId));
        return body;
    }

    private UserImportRow importRow(String username, String deptKey) {
        UserImportRow row = new UserImportRow();
        row.setUsername(username);
        row.setNickname(username);
        row.setDeptKey(deptKey);
        row.setRoleKeys("common");
        return row;
    }

    private byte[] workbook(List<UserImportRow> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, UserImportRow.class).sheet("用户").doWrite(new ArrayList<>(rows));
        return out.toByteArray();
    }
}

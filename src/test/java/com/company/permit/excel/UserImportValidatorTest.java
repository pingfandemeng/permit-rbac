package com.company.permit.excel;

import com.company.permit.system.user.excel.UserImportRow;
import com.company.permit.system.user.excel.UserImportValidator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class UserImportValidatorTest {

    @Test
    public void validate_合法行_无错误() {
        UserImportRow row = row(2, "zhangsan", "张三", "13800001111", "a@b.com", "RD", "common");
        List<String> errors = UserImportValidator.validate(Collections.singletonList(row), lookup());
        assertTrue(errors.isEmpty());
    }

    @Test
    public void validate_用户名重复与部门不存在_按行返回() {
        UserImportRow first = row(2, "admin", "管理员", "", "", "RD", "common");
        UserImportRow second = row(3, "lisi", "李四", "13800001111", "", "NONE", "common");
        List<String> errors = UserImportValidator.validate(Arrays.asList(first, second), lookup());
        assertEquals(2, errors.size());
        assertTrue(errors.get(0).contains("第 2 行"));
        assertTrue(errors.get(0).contains("用户名已存在"));
        assertTrue(errors.get(1).contains("第 3 行"));
        assertTrue(errors.get(1).contains("部门编码不存在"));
    }

    @Test
    public void validate_文件内用户名重复_整批失败() {
        UserImportRow first = row(2, "zhangsan", "张三", "", "", "RD", "common");
        UserImportRow second = row(3, "zhangsan", "张三2", "", "", "RD", "common");
        List<String> errors = UserImportValidator.validate(Arrays.asList(first, second), lookup());
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("第 3 行"));
        assertTrue(errors.get(0).contains("用户名在文件中重复"));
    }

    @Test
    public void validate_超过上限_直接拒绝() {
        List<UserImportRow> rows = new ArrayList<>();
        for (int i = 0; i < UserImportValidator.MAX_ROWS + 1; i++) {
            rows.add(row(i + 2, "u" + i, "名", "", "", "RD", "common"));
        }
        List<String> errors = UserImportValidator.validate(rows, lookup());
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("5000"));
    }

    @Test
    public void validate_角色权限超出操作员_按行返回且不误伤超管提示() {
        UserImportRow row = row(2, "zhangsan", "张三", "", "", "RD", "sysAdmin,common");
        List<String> errors = UserImportValidator.validate(Collections.singletonList(row), new LookupStub() {
            @Override
            public boolean withinOwnPermissions(String roleKey) {
                return !"sysAdmin".equals(roleKey);
            }
        });
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("第 2 行"));
        assertTrue(errors.get(0).contains("不能分配超出自身权限的角色"));
        assertTrue(errors.get(0).contains("sysAdmin"));
    }

    @Test
    public void validate_空文件() {
        List<String> errors = UserImportValidator.validate(Collections.emptyList(), lookup());
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("没有数据"));
    }

    private static UserImportRow row(int line, String username, String nickname, String phone, String email,
                                     String deptKey, String roleKeys) {
        UserImportRow row = new UserImportRow();
        row.setExcelRow(line);
        row.setUsername(username);
        row.setNickname(nickname);
        row.setPhone(phone);
        row.setEmail(email);
        row.setDeptKey(deptKey);
        row.setRoleKeys(roleKeys);
        return row;
    }

    private static UserImportValidator.Lookup lookup() {
        return new LookupStub();
    }

    private static class LookupStub implements UserImportValidator.Lookup {
        private final Map<String, Long> depts = new HashMap<>();
        private final Map<String, Long> roles = new HashMap<>();

        LookupStub() {
            depts.put("RD", 101L);
            roles.put("common", 4L);
            roles.put("admin", 1L);
            roles.put("sysAdmin", 2L);
        }

        @Override
        public boolean usernameExists(String username) {
            return "admin".equals(username);
        }

        @Override
        public boolean phoneExists(String phone) {
            return false;
        }

        @Override
        public Long enabledDeptId(String deptKey) {
            return depts.get(deptKey);
        }

        @Override
        public boolean deptInScope(Long deptId) {
            return true;
        }

        @Override
        public Long enabledRoleId(String roleKey) {
            return roles.get(roleKey);
        }

        @Override
        public boolean canAssignRole(String roleKey) {
            return !"admin".equals(roleKey);
        }
    }
}

package com.company.permit.system.user.excel;

import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class UserImportValidator {
    public static final int MAX_ROWS = 5000;

    private UserImportValidator() {
    }

    public interface Lookup {
        boolean usernameExists(String username);

        boolean phoneExists(String phone);

        Long enabledDeptId(String deptKey);

        boolean deptInScope(Long deptId);

        Long enabledRoleId(String roleKey);

        boolean canAssignRole(String roleKey);

        /**
         * 角色的权限不超过当前操作员。默认放行，由导入服务按登录人覆盖。
         */
        default boolean withinOwnPermissions(String roleKey) {
            return true;
        }
    }

    public static List<String> validate(List<UserImportRow> rows, Lookup lookup) {
        List<String> errors = new ArrayList<>();
        if (rows == null || rows.isEmpty()) {
            errors.add("导入文件没有数据");
            return errors;
        }
        if (rows.size() > MAX_ROWS) {
            errors.add("导入行数超过上限 " + MAX_ROWS);
            return errors;
        }
        Set<String> seenUser = new HashSet<>();
        Set<String> seenPhone = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            UserImportRow row = rows.get(i);
            int line = row.getExcelRow() == null ? i + 2 : row.getExcelRow();
            String username = trim(row.getUsername());
            String nickname = trim(row.getNickname());
            String phone = trim(row.getPhone());
            String email = trim(row.getEmail());
            String deptKey = trim(row.getDeptKey());
            String roleKeys = trim(row.getRoleKeys());
            if (!StringUtils.hasText(username)) {
                errors.add("第 " + line + " 行：用户名不能为空");
                continue;
            }
            if (username.length() < 2 || username.length() > 50) {
                errors.add("第 " + line + " 行：用户名长度须为 2-50");
            }
            if (!StringUtils.hasText(nickname) || nickname.length() > 50) {
                errors.add("第 " + line + " 行：姓名不能为空且不超过 50 字");
            }
            if (!seenUser.add(username)) {
                errors.add("第 " + line + " 行：用户名在文件中重复");
            } else if (lookup.usernameExists(username)) {
                errors.add("第 " + line + " 行：用户名已存在");
            }
            if (StringUtils.hasText(phone)) {
                if (phone.length() > 20) {
                    errors.add("第 " + line + " 行：手机号过长");
                } else if (!seenPhone.add(phone)) {
                    errors.add("第 " + line + " 行：手机号在文件中重复");
                } else if (lookup.phoneExists(phone)) {
                    errors.add("第 " + line + " 行：手机号已被使用");
                }
            }
            if (StringUtils.hasText(email) && (email.length() > 50 || !email.contains("@"))) {
                errors.add("第 " + line + " 行：邮箱格式不正确");
            }
            if (!StringUtils.hasText(deptKey)) {
                errors.add("第 " + line + " 行：部门编码不能为空");
            } else {
                Long deptId = lookup.enabledDeptId(deptKey);
                if (deptId == null) {
                    errors.add("第 " + line + " 行：部门编码不存在或已停用");
                } else if (!lookup.deptInScope(deptId)) {
                    errors.add("第 " + line + " 行：部门不在数据权限范围内");
                }
            }
            if (!StringUtils.hasText(roleKeys)) {
                errors.add("第 " + line + " 行：角色编码不能为空");
            } else {
                for (String roleKey : splitRoles(roleKeys)) {
                    if (lookup.enabledRoleId(roleKey) == null) {
                        errors.add("第 " + line + " 行：角色编码不存在或已停用（" + roleKey + "）");
                    } else if (!lookup.canAssignRole(roleKey)) {
                        errors.add("第 " + line + " 行：不能分配超级管理员角色");
                    } else if (!lookup.withinOwnPermissions(roleKey)) {
                        errors.add("第 " + line + " 行：不能分配超出自身权限的角色（" + roleKey + "）");
                    }
                }
            }
        }
        return errors;
    }

    public static List<String> splitRoles(String roleKeys) {
        String[] parts = roleKeys.split("[,，]");
        List<String> keys = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String part : parts) {
            String key = part.trim();
            if (StringUtils.hasText(key) && seen.add(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}

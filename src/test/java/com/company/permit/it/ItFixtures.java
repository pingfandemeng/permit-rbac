package com.company.permit.it;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 集成测试数据：部门沿用种子数据（100 总公司 / 101 研发部 / 103 研发一组 / 102 市场部），
 * 角色、用户使用 9000 以上的固定 ID，每个测试类开始前整体重建，不碰种子之外的数据。
 */
public final class ItFixtures {

    public static final String PASSWORD = "Test@123456";

    public static final long DEPT_ROOT = 100;
    public static final long DEPT_RD = 101;
    public static final long DEPT_MKT = 102;
    public static final long DEPT_RD01 = 103;

    public static final long ROLE_SELF = 9001;
    public static final long ROLE_DEPT = 9002;
    public static final long ROLE_DEPT_CHILD = 9003;
    public static final long ROLE_CUSTOM = 9004;
    public static final long ROLE_ALL = 9005;
    public static final long ROLE_NONE = 9006;

    public static final String IT_SELF = "it_self";
    public static final String IT_DEPT = "it_dept";
    public static final String IT_DEPT_CHILD = "it_dept_child";
    public static final String IT_CUSTOM = "it_custom";
    public static final String IT_ALL = "it_all";
    public static final String IT_NONE = "it_none";
    public static final String IT_MULTI = "it_multi";
    public static final String IT_SYS = "it_sys";
    public static final String T_RD = "t_rd";
    public static final String T_RD01 = "t_rd01";
    public static final String T_MKT = "t_mkt";
    public static final String T_MKT_BY_SELF = "t_mkt_by_self";
    public static final String T_ROOT = "t_root";

    public static final Map<String, Long> USER_IDS = new LinkedHashMap<>();

    static {
        USER_IDS.put(IT_SELF, 9101L);
        USER_IDS.put(IT_DEPT, 9102L);
        USER_IDS.put(IT_DEPT_CHILD, 9103L);
        USER_IDS.put(IT_CUSTOM, 9104L);
        USER_IDS.put(IT_ALL, 9105L);
        USER_IDS.put(IT_NONE, 9106L);
        USER_IDS.put(IT_MULTI, 9107L);
        USER_IDS.put(IT_SYS, 9108L);
        USER_IDS.put(T_RD, 9201L);
        USER_IDS.put(T_RD01, 9202L);
        USER_IDS.put(T_MKT, 9203L);
        USER_IDS.put(T_MKT_BY_SELF, 9204L);
        USER_IDS.put(T_ROOT, 9205L);
    }

    private static final List<Long> USER_MENUS = Arrays.asList(100L, 1001L, 1002L, 1003L, 1004L, 1007L);
    private static final List<Long> IMPORT_EXPORT_MENUS = Arrays.asList(1005L, 1006L);
    private static final List<Long> DEPT_MENUS = Arrays.asList(103L, 1031L, 1032L, 1033L, 1034L);
    private static final List<Long> ROLE_MENUS = Arrays.asList(101L, 1011L, 1012L, 1013L, 1014L);

    private ItFixtures() {
    }

    public static long id(String username) {
        return USER_IDS.get(username);
    }

    public static Set<String> fixtureUsernames() {
        return USER_IDS.keySet();
    }

    public static void reset(JdbcTemplate jdbc, StringRedisTemplate redis) {
        String db = jdbc.queryForObject("SELECT DATABASE()", String.class);
        if (db == null || !db.contains("test")) {
            throw new IllegalStateException("集成测试只能连接名称含 test 的库，当前为 " + db);
        }
        jdbc.update("DELETE FROM sys_user_role WHERE user_id >= 9000 OR role_id >= 9000");
        jdbc.update("DELETE FROM sys_role_menu WHERE role_id >= 9000");
        jdbc.update("DELETE FROM sys_role_dept WHERE role_id >= 9000");
        jdbc.update("DELETE FROM sys_user WHERE user_id >= 9000");
        jdbc.update("DELETE FROM sys_role WHERE role_id >= 9000");
        jdbc.update("DELETE FROM sys_app WHERE app_name LIKE 'it-%'");
        jdbc.update("UPDATE sys_dept SET parent_id = 101, ancestors = '0,100,101' WHERE dept_id = 103");

        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        jdbc.update("UPDATE sys_user SET password = ?, pwd_reset_flag = '0', status = '0', lock_status = '0' WHERE user_id = 1", hash);

        role(jdbc, ROLE_SELF, "it_self", "4", USER_MENUS, DEPT_MENUS);
        role(jdbc, ROLE_DEPT, "it_dept", "3", USER_MENUS, DEPT_MENUS, IMPORT_EXPORT_MENUS);
        role(jdbc, ROLE_DEPT_CHILD, "it_dept_child", "2", USER_MENUS, DEPT_MENUS, IMPORT_EXPORT_MENUS);
        role(jdbc, ROLE_CUSTOM, "it_custom", "5", USER_MENUS, DEPT_MENUS, IMPORT_EXPORT_MENUS);
        role(jdbc, ROLE_ALL, "it_all", "1", USER_MENUS, DEPT_MENUS, IMPORT_EXPORT_MENUS, ROLE_MENUS);
        role(jdbc, ROLE_NONE, "it_none", "4");
        jdbc.update("INSERT INTO sys_role_dept (role_id, dept_id) VALUES (?, ?)", ROLE_CUSTOM, DEPT_MKT);

        user(jdbc, hash, IT_SELF, DEPT_RD, "1", ROLE_SELF);
        user(jdbc, hash, IT_DEPT, DEPT_RD, "1", ROLE_DEPT);
        user(jdbc, hash, IT_DEPT_CHILD, DEPT_RD, "1", ROLE_DEPT_CHILD);
        user(jdbc, hash, IT_CUSTOM, DEPT_RD, "1", ROLE_CUSTOM);
        user(jdbc, hash, IT_ALL, DEPT_ROOT, "1", ROLE_ALL);
        user(jdbc, hash, IT_NONE, DEPT_RD, "1", ROLE_NONE);
        user(jdbc, hash, IT_MULTI, DEPT_RD01, "1", ROLE_DEPT, ROLE_CUSTOM);
        user(jdbc, hash, IT_SYS, DEPT_ROOT, "1", 2L);
        user(jdbc, hash, T_RD, DEPT_RD, "1");
        user(jdbc, hash, T_RD01, DEPT_RD01, "1");
        user(jdbc, hash, T_MKT, DEPT_MKT, "1");
        user(jdbc, hash, T_MKT_BY_SELF, DEPT_MKT, String.valueOf(id(IT_SELF)));
        user(jdbc, hash, T_ROOT, DEPT_ROOT, "1");

        clearRedis(redis);
    }

    public static void clearRedis(StringRedisTemplate redis) {
        deleteByPatterns(redis, "sa:datascope:*", "sa:permission:*", "repeat:*", "limit:ip:*",
                "pwd:retry:*", "app:*", "sys:config:*");
    }

    public static void clearLoginGuards(StringRedisTemplate redis) {
        deleteByPatterns(redis, "repeat:*", "limit:ip:*", "pwd:retry:*");
    }

    private static void deleteByPatterns(StringRedisTemplate redis, String... patterns) {
        for (String pattern : patterns) {
            Set<String> keys = redis.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redis.delete(keys);
            }
        }
    }

    @SafeVarargs
    private static void role(JdbcTemplate jdbc, long roleId, String key, String scope, List<Long>... menuGroups) {
        jdbc.update("INSERT INTO sys_role (role_id, role_name, role_key, data_scope, dept_admin_flag, status, sort, create_by, create_time) "
                + "VALUES (?, ?, ?, ?, '0', '0', ?, '1', NOW())", roleId, key, key, scope, roleId);
        for (List<Long> group : menuGroups) {
            for (Long menuId : group) {
                jdbc.update("INSERT INTO sys_role_menu (role_id, menu_id) VALUES (?, ?)", roleId, menuId);
            }
        }
    }

    private static void user(JdbcTemplate jdbc, String hash, String username, long deptId, String createBy, Long... roleIds) {
        long userId = id(username);
        jdbc.update("INSERT INTO sys_user (user_id, username, password, nickname, phone, email, dept_id, status, pwd_reset_flag, "
                + "lock_status, version, create_by, create_time) VALUES (?, ?, ?, ?, '', '', ?, '0', '0', '0', 0, ?, NOW())",
                userId, username, hash, username, deptId, createBy);
        for (Long roleId : roleIds) {
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", userId, roleId);
        }
    }
}

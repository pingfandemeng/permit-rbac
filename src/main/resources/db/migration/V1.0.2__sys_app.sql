CREATE TABLE sys_app (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  app_id      VARCHAR(32)  NOT NULL                COMMENT '接入方 appId（对外标识）',
  app_name    VARCHAR(100) NOT NULL                COMMENT '接入方名称',
  secret_hash CHAR(64)     NOT NULL                COMMENT 'appSecret 的 SHA-256 摘要，明文不落库',
  secret_hint VARCHAR(16)  NOT NULL DEFAULT ''     COMMENT 'appSecret 末 4 位提示',
  qps_limit   INT          NOT NULL DEFAULT 500    COMMENT '/api/auth/check 每秒调用上限',
  owner       VARCHAR(100) NOT NULL DEFAULT ''     COMMENT '负责人/联系方式',
  status      CHAR(1)      NOT NULL DEFAULT '0'    COMMENT '0正常 1停用',
  version     INT          NOT NULL DEFAULT 0      COMMENT '乐观锁版本',
  del_flag    CHAR(1)      NOT NULL DEFAULT '0'    COMMENT '0正常 2删除',
  create_by   VARCHAR(64)  NOT NULL DEFAULT '',
  create_time DATETIME,
  update_by   VARCHAR(64)  NOT NULL DEFAULT '',
  update_time DATETIME,
  remark      VARCHAR(500),
  PRIMARY KEY (id),
  UNIQUE KEY uk_app_id (app_id),
  KEY idx_app_name (app_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='接入方凭证表';

INSERT INTO sys_menu (menu_id, parent_id, menu_name, menu_type, path, component, perms, order_num, visible, icon, create_by, create_time) VALUES
(105,  1,   '接入方管理',   'C', 'app', 'system/app/index', 'system:app:list',      6, '0', 'key', '1', NOW()),
(1051, 105, '接入方查询',   'F', '', '', 'system:app:query',       1, '0', '', '1', NOW()),
(1052, 105, '接入方新增',   'F', '', '', 'system:app:add',         2, '0', '', '1', NOW()),
(1053, 105, '接入方修改',   'F', '', '', 'system:app:edit',        3, '0', '', '1', NOW()),
(1054, 105, '接入方删除',   'F', '', '', 'system:app:remove',      4, '0', '', '1', NOW()),
(1055, 105, '重置接入密钥', 'F', '', '', 'system:app:resetSecret', 5, '0', '', '1', NOW());

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
JOIN sys_menu m ON m.menu_id IN (105, 1051, 1052, 1053, 1054, 1055)
WHERE r.role_id IN (1, 2)
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id
  );

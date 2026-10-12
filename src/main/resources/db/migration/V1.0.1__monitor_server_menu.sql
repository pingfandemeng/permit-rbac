INSERT INTO sys_menu (menu_id, parent_id, menu_name, menu_type, path, component, perms, order_num, visible, icon, create_by, create_time) VALUES
(203, 2, '服务监控', 'C', 'server', 'monitor/server/index', 'monitor:server:list', 4, '0', 'monitor', '1', NOW()),
(2031, 203, '服务监控查询', 'F', '', '', 'monitor:server:query', 1, '0', '', '1', NOW());

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM sys_role r
JOIN sys_menu m ON m.menu_id IN (203, 2031)
WHERE r.role_id IN (1, 2)
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id
  );

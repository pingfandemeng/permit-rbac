INSERT INTO sys_config (config_name, config_key, config_value, config_type, create_by, create_time, remark)
SELECT '密码有效期（天）', 'sys.pwd.expireDays', '90', '1', '1', NOW(), '超过天数未改密则登录后须先修改密码；0 表示不启用，取值 0-3650'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'sys.pwd.expireDays');

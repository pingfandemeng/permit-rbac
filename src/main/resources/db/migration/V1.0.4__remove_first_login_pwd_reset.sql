-- 首次登录不再强制修改密码。
-- 只清理从未登录过的账号和内置 admin 的强制改密标记；管理员重置密码（已登录过的其他账号）仍保留标记。
UPDATE sys_user
SET pwd_reset_flag = '0'
WHERE pwd_reset_flag = '1'
  AND (last_login_time IS NULL OR user_id = 1);

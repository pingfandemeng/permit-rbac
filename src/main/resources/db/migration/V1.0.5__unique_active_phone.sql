-- 手机号在“正常用户”范围内唯一。
-- 使用生成列而不是直接给 phone 加唯一索引：空手机号、已逻辑删除用户不参与唯一约束。
-- 若升级时已存在重复的有效手机号，请先执行：
--   SELECT phone, COUNT(*) FROM sys_user WHERE del_flag = '0' AND phone <> '' GROUP BY phone HAVING COUNT(*) > 1;
-- 清理重复数据后再执行迁移。
ALTER TABLE sys_user
  ADD COLUMN phone_active VARCHAR(20)
    GENERATED ALWAYS AS (
      CASE WHEN del_flag = '0' AND phone <> '' THEN phone ELSE NULL END
    ) STORED COMMENT '正常用户手机号，用于唯一约束';

CREATE UNIQUE INDEX uk_phone_active ON sys_user (phone_active);

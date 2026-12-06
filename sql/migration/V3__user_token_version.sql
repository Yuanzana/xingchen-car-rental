-- 禁用用户/改密后旧 JWT 立即失效（已部署环境执行一次；新库由 schema.sql 直接包含该列）
ALTER TABLE sys_user
  ADD COLUMN token_version INT NOT NULL DEFAULT 0 COMMENT '令牌版本，禁用/改密时自增使旧 JWT 失效';

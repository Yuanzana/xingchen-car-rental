-- 知识库向量化失败原因（已部署环境执行一次）
ALTER TABLE ai_kb_doc
  ADD COLUMN embed_error VARCHAR(500) DEFAULT NULL COMMENT '向量化失败原因';

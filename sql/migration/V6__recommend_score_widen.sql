-- V6：推荐分数列扩容（R-05）
-- user_behavior 的权重按行累加、随浏览次数无限增长；score = Σ(相似度 × 权重) 很容易超过 DECIMAL(6,4) 的上限 99.9999，
-- 严格模式下直接 Out of range 导致首页推荐接口 500。代码侧已对权重封顶（MAX_WEIGHT=50），列宽同步放宽到 DECIMAL(12,4)。

ALTER TABLE recommend_result
  MODIFY COLUMN score DECIMAL(12,4) NOT NULL COMMENT 'UserCF 分数，权重已封顶后仍留足余量';

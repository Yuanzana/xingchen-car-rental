-- 订单资金操作幂等键：已部署环境执行一次即可（新库由 schema.sql 直接创建）
CREATE TABLE IF NOT EXISTS order_money_op (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  order_id    BIGINT       NOT NULL,
  op          VARCHAR(32)  NOT NULL,
  amount      DECIMAL(12,2) NOT NULL DEFAULT 0,
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_op (order_id, op)
) ENGINE=InnoDB COMMENT='订单资金操作幂等键（重复支付/退款防护）';

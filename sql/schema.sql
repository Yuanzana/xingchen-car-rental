-- ============================================================
-- AI 智能汽车租赁系统 · 数据库脚本 (MySQL 8.0)
-- 字符集 utf8mb4 / 引擎 InnoDB
-- 说明：本脚本为「汽车租赁」领域模型，非房源/租房模型
-- ============================================================

CREATE DATABASE IF NOT EXISTS car_rental
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE car_rental;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ============================================================
-- 一、系统与权限
-- ============================================================

DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  username      VARCHAR(50)  NOT NULL COMMENT '登录名',
  password      VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
  nickname      VARCHAR(50)  DEFAULT NULL,
  phone         VARCHAR(20)  DEFAULT NULL,
  email         VARCHAR(100) DEFAULT NULL,
  avatar        VARCHAR(255) DEFAULT NULL,
  gender        TINYINT      DEFAULT 0 COMMENT '0未知 1男 2女',
  real_name     VARCHAR(50)  DEFAULT NULL COMMENT '实名',
  id_card       VARCHAR(32)  DEFAULT NULL COMMENT '身份证（脱敏存储）',
  driver_license VARCHAR(32) DEFAULT NULL COMMENT '驾照号',
  auth_status   TINYINT      DEFAULT 0 COMMENT '实名认证 0未提交 1待审 2通过 3驳回',
  auth_remark   VARCHAR(255) DEFAULT NULL,
  role          VARCHAR(20)  NOT NULL DEFAULT 'CUSTOMER' COMMENT 'CUSTOMER/MERCHANT/ADMIN',
  status        TINYINT      DEFAULT 1 COMMENT '1正常 0禁用',
  token_version INT          NOT NULL DEFAULT 0 COMMENT '令牌版本，禁用/改密时自增使旧 JWT 失效',
  last_login    DATETIME     DEFAULT NULL,
  create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted       TINYINT      DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_phone (phone),
  KEY idx_role (role)
) ENGINE=InnoDB COMMENT='用户（三端共用）';

DROP TABLE IF EXISTS sys_config;
CREATE TABLE sys_config (
  id           BIGINT      NOT NULL AUTO_INCREMENT,
  config_key   VARCHAR(64) NOT NULL,
  config_value TEXT        DEFAULT NULL,
  encrypted    TINYINT     DEFAULT 0 COMMENT '1表示值加密存储（如 API Key）',
  remark       VARCHAR(255) DEFAULT NULL,
  update_time  DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_key (config_key)
) ENGINE=InnoDB COMMENT='系统配置 / AI 参数';

DROP TABLE IF EXISTS sys_file;
CREATE TABLE sys_file (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  biz_type    VARCHAR(32)  DEFAULT NULL COMMENT 'car/avatar/report/kb',
  origin_name VARCHAR(255) DEFAULT NULL,
  url         VARCHAR(500) NOT NULL,
  size        BIGINT       DEFAULT 0,
  uploader_id BIGINT       DEFAULT NULL,
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_biz (biz_type)
) ENGINE=InnoDB COMMENT='文件表';

-- ============================================================
-- 二、车商与门店
-- ============================================================

DROP TABLE IF EXISTS merchant;
CREATE TABLE merchant (
  id           BIGINT       NOT NULL AUTO_INCREMENT,
  user_id      BIGINT       NOT NULL COMMENT '法人账号 sys_user.id',
  name         VARCHAR(100) NOT NULL COMMENT '公司/门店名',
  license_no   VARCHAR(64)  DEFAULT NULL COMMENT '营业执照号',
  license_img  VARCHAR(255) DEFAULT NULL,
  legal_person VARCHAR(50)  DEFAULT NULL,
  contact_phone VARCHAR(20) DEFAULT NULL,
  city_code    VARCHAR(20)  DEFAULT NULL,
  address      VARCHAR(255) DEFAULT NULL,
  intro        TEXT         DEFAULT NULL,
  audit_status TINYINT      DEFAULT 0 COMMENT '0待审 1通过 2驳回',
  audit_remark VARCHAR(255) DEFAULT NULL,
  score        DECIMAL(2,1) DEFAULT 5.0 COMMENT '综合评分',
  status       TINYINT      DEFAULT 1,
  create_time  DATETIME     DEFAULT CURRENT_TIMESTAMP,
  update_time  DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted      TINYINT      DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_user (user_id),
  KEY idx_audit (audit_status)
) ENGINE=InnoDB COMMENT='车商（原租房项目的房东，业务语义已重构）';

DROP TABLE IF EXISTS store;
CREATE TABLE store (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  merchant_id   BIGINT       NOT NULL,
  name          VARCHAR(100) NOT NULL COMMENT '网点名（如 虹桥机场店）',
  city_code     VARCHAR(20)  NOT NULL,
  address       VARCHAR(255) DEFAULT NULL,
  lng           DECIMAL(10,6) DEFAULT NULL COMMENT 'GCJ-02 经度',
  lat           DECIMAL(10,6) DEFAULT NULL COMMENT 'GCJ-02 纬度',
  phone         VARCHAR(20)  DEFAULT NULL,
  open_time     VARCHAR(10)  DEFAULT '08:00',
  close_time    VARCHAR(10)  DEFAULT '20:00',
  support_return TINYINT     DEFAULT 1 COMMENT '是否支持异地还车',
  status        TINYINT      DEFAULT 1,
  create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_merchant (merchant_id),
  KEY idx_city (city_code)
) ENGINE=InnoDB COMMENT='取还车网点';

-- ============================================================
-- 三、车辆主数据
-- ============================================================

DROP TABLE IF EXISTS car_brand;
CREATE TABLE car_brand (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  name       VARCHAR(50) NOT NULL,
  logo       VARCHAR(255) DEFAULT NULL,
  initial    CHAR(1)     DEFAULT NULL COMMENT '首字母，用于索引栏',
  sort       INT         DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_name (name)
) ENGINE=InnoDB COMMENT='品牌';

DROP TABLE IF EXISTS car_series;
CREATE TABLE car_series (
  id       BIGINT      NOT NULL AUTO_INCREMENT,
  brand_id BIGINT      NOT NULL,
  name     VARCHAR(80) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_brand (brand_id)
) ENGINE=InnoDB COMMENT='车系';

DROP TABLE IF EXISTS car;
CREATE TABLE car (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  merchant_id   BIGINT       NOT NULL,
  store_id      BIGINT       NOT NULL COMMENT '默认取车网点',
  city_code     VARCHAR(20)  NOT NULL COMMENT '冗余，便于筛选',
  title         VARCHAR(120) NOT NULL COMMENT '如 宝马3系 2023款 325Li',
  brand_id      BIGINT       DEFAULT NULL,
  series_id     BIGINT       DEFAULT NULL,
  category      TINYINT      DEFAULT 1 COMMENT '1经济 2舒适 3豪华 4SUV 5MPV 6新能源',
  plate_no      VARCHAR(20)  NOT NULL COMMENT '车牌（唯一索引 uk_plate；展示时脱敏）',
  seat_num      TINYINT      DEFAULT 5,
  gearbox       TINYINT      DEFAULT 1 COMMENT '1自动 2手动',
  energy        TINYINT      DEFAULT 1 COMMENT '1汽油 2纯电 3混动',
  displacement  VARCHAR(20)  DEFAULT NULL COMMENT '排量/续航',
  day_price     DECIMAL(10,2) NOT NULL COMMENT '日租金',
  deposit       DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '押金',
  mileage       INT          DEFAULT 0 COMMENT '表显里程 km',
  register_date DATE         DEFAULT NULL COMMENT '上牌日期',
  insurance_expire DATE      DEFAULT NULL,
  inspect_expire   DATE      DEFAULT NULL,
  cover_img     VARCHAR(255) DEFAULT NULL,
  description   TEXT         DEFAULT NULL COMMENT '可由 AI 文案助手生成',
  tags          VARCHAR(255) DEFAULT NULL COMMENT '免费取消,不限里程,含基础保险',
  score         DECIMAL(2,1) DEFAULT 5.0,
  rent_count    INT          DEFAULT 0 COMMENT '累计出租次数',
  status        TINYINT      DEFAULT 0 COMMENT '0下架 1上架 2维护中',
  audit_status  TINYINT      DEFAULT 0 COMMENT '0待审 1通过 2驳回',
  audit_remark  VARCHAR(255) DEFAULT NULL,
  create_time   DATETIME     DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted       TINYINT      DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_plate (plate_no),
  KEY idx_merchant (merchant_id),
  KEY idx_city_status (city_code, status),
  KEY idx_category (category),
  KEY idx_price (day_price),
  KEY idx_brand (brand_id)
) ENGINE=InnoDB COMMENT='车辆';

DROP TABLE IF EXISTS car_image;
CREATE TABLE car_image (
  id       BIGINT       NOT NULL AUTO_INCREMENT,
  car_id   BIGINT       NOT NULL,
  url      VARCHAR(255) NOT NULL,
  sort     INT          DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_car (car_id)
) ENGINE=InnoDB COMMENT='车辆图集';

-- 核心：按天占位，防超卖
DROP TABLE IF EXISTS car_calendar;
CREATE TABLE car_calendar (
  id         BIGINT       NOT NULL AUTO_INCREMENT,
  car_id     BIGINT       NOT NULL,
  biz_date   DATE         NOT NULL,
  status     TINYINT      NOT NULL DEFAULT 0 COMMENT '0可租 1已租 2锁定(待支付) 3维护',
  order_id   BIGINT       DEFAULT NULL,
  price      DECIMAL(10,2) DEFAULT NULL COMMENT '当日价，空则取 car.day_price',
  PRIMARY KEY (id),
  UNIQUE KEY uk_car_date (car_id, biz_date),
  KEY idx_order (order_id)
) ENGINE=InnoDB COMMENT='车辆可用日历（唯一索引防并发占位）';

-- ============================================================
-- 四、交易
-- ============================================================

DROP TABLE IF EXISTS rental_order;
CREATE TABLE rental_order (
  id             BIGINT       NOT NULL AUTO_INCREMENT,
  order_no       VARCHAR(32)  NOT NULL,
  user_id        BIGINT       NOT NULL,
  merchant_id    BIGINT       NOT NULL,
  car_id         BIGINT       NOT NULL,
  car_title      VARCHAR(120) DEFAULT NULL COMMENT '快照，防车辆改名后历史订单失真',
  store_id       BIGINT       NOT NULL COMMENT '取车网点',
  return_store_id BIGINT      DEFAULT NULL COMMENT '还车网点，异地时不同',
  start_time     DATETIME     NOT NULL,
  end_time       DATETIME     NOT NULL,
  rent_days      INT          NOT NULL,
  day_price      DECIMAL(10,2) NOT NULL,
  rent_amount    DECIMAL(10,2) NOT NULL COMMENT '租金',
  insurance_amount DECIMAL(10,2) DEFAULT 0,
  one_way_fee    DECIMAL(10,2) DEFAULT 0 COMMENT '异地还车费',
  discount_amount DECIMAL(10,2) DEFAULT 0,
  deposit_amount DECIMAL(10,2) DEFAULT 0 COMMENT '押金（冻结，不参与营收）',
  total_amount   DECIMAL(10,2) NOT NULL COMMENT '应付 = 租金+保险+异地费-优惠',
  status         TINYINT      NOT NULL DEFAULT 10
        COMMENT '10待支付 20待取车 30租用中 40待还车 50已完成 60已取消 70退款中 80已退款 90异常',
  pay_time       DATETIME     DEFAULT NULL,
  pay_type       TINYINT      DEFAULT NULL COMMENT '1钱包 2模拟在线支付',
  pay_no         VARCHAR(64)  DEFAULT NULL,
  pickup_time    DATETIME     DEFAULT NULL COMMENT '实际取车',
  return_time    DATETIME     DEFAULT NULL COMMENT '实际还车',
  return_mileage INT          DEFAULT NULL,
  cancel_reason  VARCHAR(255) DEFAULT NULL,
  remark         VARCHAR(255) DEFAULT NULL,
  create_time    DATETIME     DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_user_status (user_id, status),
  KEY idx_merchant (merchant_id),
  KEY idx_car (car_id),
  KEY idx_create (create_time)
) ENGINE=InnoDB COMMENT='租赁订单';

DROP TABLE IF EXISTS order_status_log;
CREATE TABLE order_status_log (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  order_id    BIGINT      NOT NULL,
  from_status TINYINT     DEFAULT NULL,
  to_status   TINYINT     NOT NULL,
  operator_id BIGINT      DEFAULT NULL,
  operator_type VARCHAR(16) DEFAULT 'USER' COMMENT 'USER/MERCHANT/ADMIN/SYSTEM',
  reason      VARCHAR(255) DEFAULT NULL,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_order (order_id, create_time)
) ENGINE=InnoDB COMMENT='订单状态流水（前端时间线数据源）';

DROP TABLE IF EXISTS order_money_op;
CREATE TABLE order_money_op (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  order_id    BIGINT       NOT NULL,
  op          VARCHAR(32)  NOT NULL COMMENT 'PAY/DEPOSIT_FREEZE/CANCEL_REFUND/CANCEL_UNFREEZE/ADMIN_REFUND/ADMIN_UNFREEZE/RETURN_UNFREEZE',
  amount      DECIMAL(12,2) NOT NULL DEFAULT 0,
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_op (order_id, op)
) ENGINE=InnoDB COMMENT='订单资金操作幂等键（重复支付/退款防护）';

DROP TABLE IF EXISTS insurance_package;
CREATE TABLE insurance_package (
  id       BIGINT       NOT NULL AUTO_INCREMENT,
  name     VARCHAR(50)  NOT NULL COMMENT '基础保障/全面保障',
  price    DECIMAL(10,2) NOT NULL COMMENT '每日价格',
  coverage VARCHAR(500) DEFAULT NULL COMMENT '保障范围说明',
  sort     INT          DEFAULT 0,
  status   TINYINT      DEFAULT 1,
  PRIMARY KEY (id)
) ENGINE=InnoDB COMMENT='保险套餐';

DROP TABLE IF EXISTS contract;
CREATE TABLE contract (
  id           BIGINT      NOT NULL AUTO_INCREMENT,
  contract_no  VARCHAR(32) NOT NULL,
  order_id     BIGINT      NOT NULL,
  user_id      BIGINT      NOT NULL,
  content      MEDIUMTEXT  DEFAULT NULL COMMENT '渲染后的合同正文',
  sign_name    VARCHAR(50) DEFAULT NULL COMMENT '签署人姓名',
  sign_time    DATETIME    DEFAULT NULL,
  sign_ip      VARCHAR(64) DEFAULT NULL,
  file_url     VARCHAR(255) DEFAULT NULL COMMENT 'PDF 地址',
  status       TINYINT     DEFAULT 0 COMMENT '0待签 1已签 2作废',
  create_time  DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_contract_no (contract_no),
  KEY idx_order (order_id)
) ENGINE=InnoDB COMMENT='电子合同';

DROP TABLE IF EXISTS wallet;
CREATE TABLE wallet (
  id            BIGINT      NOT NULL AUTO_INCREMENT,
  user_id       BIGINT      NOT NULL,
  balance       DECIMAL(12,2) DEFAULT 0 COMMENT '可用余额',
  frozen        DECIMAL(12,2) DEFAULT 0 COMMENT '冻结（押金）',
  update_time   DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user (user_id)
) ENGINE=InnoDB COMMENT='钱包';

DROP TABLE IF EXISTS wallet_flow;
CREATE TABLE wallet_flow (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  user_id     BIGINT       NOT NULL,
  type        TINYINT      NOT NULL COMMENT '1充值 2支付 3退款 4冻结 5解冻 6扣款(违约金)',
  amount      DECIMAL(12,2) NOT NULL COMMENT '正数入账，负数出账',
  balance_after DECIMAL(12,2) DEFAULT NULL,
  biz_type    VARCHAR(32)  DEFAULT NULL COMMENT 'ORDER/DEPOSIT/RECHARGE',
  biz_id      BIGINT       DEFAULT NULL,
  remark      VARCHAR(255) DEFAULT NULL,
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_user_time (user_id, create_time)
) ENGINE=InnoDB COMMENT='钱包流水';

DROP TABLE IF EXISTS payment;
CREATE TABLE payment (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  pay_no      VARCHAR(64)  NOT NULL,
  order_id    BIGINT       NOT NULL,
  user_id     BIGINT       NOT NULL,
  amount      DECIMAL(10,2) NOT NULL,
  channel     TINYINT      DEFAULT 1 COMMENT '1钱包 2模拟在线',
  status      TINYINT      DEFAULT 0 COMMENT '0待支付 1成功 2失败 3已退',
  paid_time   DATETIME     DEFAULT NULL,
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_pay_no (pay_no),
  KEY idx_order (order_id)
) ENGINE=InnoDB COMMENT='支付单';

DROP TABLE IF EXISTS refund;
CREATE TABLE refund (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  refund_no   VARCHAR(64)  NOT NULL,
  order_id    BIGINT       NOT NULL,
  payment_id  BIGINT       DEFAULT NULL,
  amount      DECIMAL(10,2) NOT NULL,
  reason      VARCHAR(255) DEFAULT NULL,
  status      TINYINT      DEFAULT 0 COMMENT '0处理中 1成功 2失败',
  create_time DATETIME     DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_refund_no (refund_no),
  KEY idx_order (order_id)
) ENGINE=InnoDB COMMENT='退款单';

-- ============================================================
-- 五、互动与运营
-- ============================================================

DROP TABLE IF EXISTS appointment;
CREATE TABLE appointment (
  id         BIGINT      NOT NULL AUTO_INCREMENT,
  user_id    BIGINT      NOT NULL,
  car_id     BIGINT      NOT NULL,
  store_id   BIGINT      DEFAULT NULL,
  appoint_time DATETIME   NOT NULL,
  type       TINYINT      DEFAULT 1 COMMENT '1到店看车 2上门试驾',
  status     TINYINT      DEFAULT 0 COMMENT '0待确认 1已确认 2已完成 3已取消',
  remark     VARCHAR(255) DEFAULT NULL,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_user (user_id),
  KEY idx_car_time (car_id, appoint_time)
) ENGINE=InnoDB COMMENT='预约看车/试驾';

DROP TABLE IF EXISTS favorite;
CREATE TABLE favorite (
  id          BIGINT   NOT NULL AUTO_INCREMENT,
  user_id     BIGINT   NOT NULL,
  car_id      BIGINT   NOT NULL,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_car (user_id, car_id)
) ENGINE=InnoDB COMMENT='收藏';

DROP TABLE IF EXISTS car_review;
CREATE TABLE car_review (
  id          BIGINT   NOT NULL AUTO_INCREMENT,
  order_id    BIGINT   NOT NULL,
  car_id      BIGINT   NOT NULL,
  user_id     BIGINT   NOT NULL,
  score       TINYINT  NOT NULL COMMENT '1-5',
  content     VARCHAR(1000) DEFAULT NULL,
  images      VARCHAR(1000) DEFAULT NULL COMMENT '逗号分隔',
  reply       VARCHAR(500)  DEFAULT NULL COMMENT '商家回复',
  status      TINYINT  DEFAULT 1 COMMENT '1显示 0隐藏',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order (order_id),
  KEY idx_car (car_id)
) ENGINE=InnoDB COMMENT='评价';

DROP TABLE IF EXISTS report;
CREATE TABLE report (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  order_id    BIGINT      DEFAULT NULL,
  car_id      BIGINT      DEFAULT NULL,
  user_id     BIGINT      NOT NULL,
  merchant_id BIGINT      DEFAULT NULL,
  type        TINYINT     DEFAULT 1 COMMENT '1故障 2事故 3违章 4其他',
  content     VARCHAR(1000) DEFAULT NULL,
  images      VARCHAR(1000) DEFAULT NULL,
  handle_status TINYINT   DEFAULT 0 COMMENT '0待处理 1处理中 2已解决',
  handle_remark VARCHAR(500) DEFAULT NULL,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_merchant (merchant_id),
  KEY idx_user (user_id)
) ENGINE=InnoDB COMMENT='报修/事故上报';

DROP TABLE IF EXISTS message;
CREATE TABLE message (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  user_id     BIGINT      NOT NULL,
  type        TINYINT     DEFAULT 1 COMMENT '1系统 2订单 3预约 4报修 5AI',
  title       VARCHAR(100) DEFAULT NULL,
  content     VARCHAR(1000) DEFAULT NULL,
  biz_id      BIGINT      DEFAULT NULL,
  is_read     TINYINT     DEFAULT 0,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_user_read (user_id, is_read)
) ENGINE=InnoDB COMMENT='站内消息';

DROP TABLE IF EXISTS banner;
CREATE TABLE banner (
  id       BIGINT      NOT NULL AUTO_INCREMENT,
  title    VARCHAR(100) DEFAULT NULL,
  image    VARCHAR(255) NOT NULL,
  link     VARCHAR(255) DEFAULT NULL,
  position TINYINT     DEFAULT 1 COMMENT '1首页轮播 2登录页',
  sort     INT         DEFAULT 0,
  status   TINYINT     DEFAULT 1,
  PRIMARY KEY (id)
) ENGINE=InnoDB COMMENT='轮播';

DROP TABLE IF EXISTS community_post;
CREATE TABLE community_post (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  user_id     BIGINT      NOT NULL,
  title       VARCHAR(120) DEFAULT NULL,
  content     TEXT        DEFAULT NULL,
  images      VARCHAR(1000) DEFAULT NULL,
  topic       VARCHAR(50) DEFAULT NULL COMMENT '如 自驾游/用车心得',
  like_count  INT         DEFAULT 0,
  comment_count INT       DEFAULT 0,
  status      TINYINT     DEFAULT 1 COMMENT '1正常 0下架 2待审',
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_topic (topic),
  KEY idx_status_time (status, create_time)
) ENGINE=InnoDB COMMENT='社区帖子';

DROP TABLE IF EXISTS community_comment;
CREATE TABLE community_comment (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  post_id     BIGINT      NOT NULL,
  user_id     BIGINT      NOT NULL,
  parent_id   BIGINT      DEFAULT NULL,
  content     VARCHAR(1000) DEFAULT NULL,
  status      TINYINT     DEFAULT 1,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_post (post_id)
) ENGINE=InnoDB COMMENT='社区评论';

DROP TABLE IF EXISTS sensitive_word;
CREATE TABLE sensitive_word (
  id      BIGINT      NOT NULL AUTO_INCREMENT,
  word    VARCHAR(64) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_word (word)
) ENGINE=InnoDB COMMENT='敏感词';

-- ============================================================
-- 六、AI 模块
-- ============================================================

DROP TABLE IF EXISTS ai_kb_doc;
CREATE TABLE ai_kb_doc (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  title       VARCHAR(150) NOT NULL,
  category    VARCHAR(50) DEFAULT NULL COMMENT '流程/押金/保险/违章',
  file_url    VARCHAR(255) DEFAULT NULL,
  content     LONGTEXT    DEFAULT NULL COMMENT '解析后的纯文本（重建向量的源）',
  chunk_count INT         DEFAULT 0,
  version     VARCHAR(20) DEFAULT 'v1',
  status      TINYINT     DEFAULT 0 COMMENT '0待处理 1已入库 2失败',
  embed_error VARCHAR(500) DEFAULT NULL COMMENT '向量化失败原因',
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_category (category)
) ENGINE=InnoDB COMMENT='知识库文档';

DROP TABLE IF EXISTS ai_kb_chunk;
CREATE TABLE ai_kb_chunk (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  doc_id      BIGINT      NOT NULL,
  chunk_index INT         NOT NULL,
  content     TEXT        NOT NULL,
  token_count INT         DEFAULT 0,
  embedding   MEDIUMTEXT  DEFAULT NULL COMMENT 'JSON 数组，备用；正式检索走向量库',
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_doc (doc_id, chunk_index)
) ENGINE=InnoDB COMMENT='知识库分块（可在启动时重建向量）';

DROP TABLE IF EXISTS ai_chat_session;
CREATE TABLE ai_chat_session (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  session_id  VARCHAR(64) NOT NULL,
  user_id     BIGINT      DEFAULT NULL COMMENT '游客可为空',
  title       VARCHAR(100) DEFAULT NULL COMMENT '首句摘要',
  message_count INT       DEFAULT 0,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_session (session_id),
  KEY idx_user (user_id)
) ENGINE=InnoDB COMMENT='AI 会话';

DROP TABLE IF EXISTS ai_chat_message;
CREATE TABLE ai_chat_message (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  session_id  VARCHAR(64) NOT NULL,
  role        VARCHAR(16) NOT NULL COMMENT 'user/assistant/tool',
  content     MEDIUMTEXT  DEFAULT NULL,
  tool_name   VARCHAR(64) DEFAULT NULL,
  tokens      INT         DEFAULT 0,
  elapsed_ms  INT         DEFAULT 0,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_session (session_id, id)
) ENGINE=InnoDB COMMENT='AI 消息';

DROP TABLE IF EXISTS ai_tool_call_log;
CREATE TABLE ai_tool_call_log (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  session_id  VARCHAR(64) DEFAULT NULL,
  user_id     BIGINT      DEFAULT NULL,
  tool_name   VARCHAR(64) NOT NULL,
  args        VARCHAR(1000) DEFAULT NULL COMMENT '脱敏后的入参',
  success     TINYINT     DEFAULT 1,
  cost_ms     INT         DEFAULT 0,
  error_msg   VARCHAR(500) DEFAULT NULL,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_tool (tool_name),
  KEY idx_time (create_time)
) ENGINE=InnoDB COMMENT='工具调用日志（看板：工具命中率/失败率）';

-- ============================================================
-- 七、推荐
-- ============================================================

DROP TABLE IF EXISTS user_behavior;
CREATE TABLE user_behavior (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  user_id     BIGINT      NOT NULL,
  car_id      BIGINT      NOT NULL,
  behavior    VARCHAR(20) NOT NULL COMMENT 'view/compare/favorite/appointment/order',
  weight      DECIMAL(4,2) DEFAULT 1.00,
  create_time DATETIME    DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_user_time (user_id, create_time),
  KEY idx_car (car_id)
) ENGINE=InnoDB COMMENT='用户行为埋点';

DROP TABLE IF EXISTS recommend_result;
CREATE TABLE recommend_result (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  user_id     BIGINT      NOT NULL,
  car_id      BIGINT      NOT NULL,
  score       DECIMAL(12,4) NOT NULL COMMENT 'UserCF 分数，权重已封顶后仍留足余量',
  reason      VARCHAR(100) DEFAULT NULL COMMENT '因为你收藏过 SUV',
  batch_date  DATE        DEFAULT NULL COMMENT '计算批次',
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_car (user_id, car_id),
  KEY idx_user_score (user_id, score DESC)
) ENGINE=InnoDB COMMENT='离线推荐结果';

SET FOREIGN_KEY_CHECKS = 1;

-- ============================================================
-- 八、初始化数据
-- ============================================================
-- 密码 123456 的 BCrypt 密文（已用 bcrypt 校验通过；如登录失败，用 BCryptPasswordEncoder 重新生成后替换）
INSERT INTO sys_user (username, password, nickname, phone, role, status) VALUES
('admin', '$2a$10$i5zuEtOdwz5O44d/4ec6W.osT48VnZCmzryoR7jhRlEgDj6cCvbCK', '平台管理员', '13800000000', 'ADMIN', 1),
('merchant', '$2a$10$i5zuEtOdwz5O44d/4ec6W.osT48VnZCmzryoR7jhRlEgDj6cCvbCK', '星辰租车', '13800000001', 'MERCHANT', 1),
('user', '$2a$10$i5zuEtOdwz5O44d/4ec6W.osT48VnZCmzryoR7jhRlEgDj6cCvbCK', '测试租客', '13800000002', 'CUSTOMER', 1);

INSERT INTO merchant (user_id, name, license_no, legal_person, contact_phone, city_code, address, audit_status, status)
VALUES (2, '星辰租车（上海）', '91310000MA1FL0000X', '张星辰', '13800000001', '310100', '上海市浦东新区XX路88号', 1, 1);

INSERT INTO store (merchant_id, name, city_code, address, lng, lat, phone, support_return) VALUES
(1, '虹桥机场店', '310100', '上海市长宁区虹桥路2550号', 121.326000, 31.197000, '021-60000001', 1),
(1, '浦东陆家嘴店', '310100', '上海市浦东新区世纪大道100号', 121.505000, 31.239000, '021-60000002', 1);

INSERT INTO car_brand (name, initial, sort) VALUES
('宝马','B',1),('奔驰','B',2),('奥迪','A',3),('比亚迪','B',4),('特斯拉','T',5),('大众','D',6),('丰田','F',7);

INSERT INTO insurance_package (name, price, coverage, sort) VALUES
('基础保障', 0, '交强险 + 三者险 20 万，车辆损失自负 2000 元以内', 1),
('全面保障', 50, '交强险 + 三者险 100 万 + 车损全赔 + 玻璃轮胎，免折旧费', 2);

INSERT INTO sys_config (config_key, config_value, encrypted, remark) VALUES
('site.name', '星辰租车', 0, '站点名称'),
('site.logo', '', 0, 'Logo 地址'),
('site.login.cover', '', 0, '登录页封面'),
('ai.enabled', 'true', 0, 'AI 助手开关'),
('ai.model', 'deepseek-chat', 0, '对话模型'),
('ai.temperature', '0.3', 0, '温度'),
('ai.daily.limit', '200', 0, '单用户每日调用上限（AiRateLimiter 运行期读取，60s 刷新）'),
('ai.api.key', '', 1, 'API Key（加密存储）'),
('ai.system.prompt', '你是星辰租车的智能助手……', 0, '系统提示词');

INSERT INTO sensitive_word (word) VALUES ('代拍'),('刷单'),('套现');

-- 示例车辆（3 台）
INSERT INTO car (merchant_id, store_id, city_code, title, brand_id, category, plate_no, seat_num, gearbox, energy,
                 displacement, day_price, deposit, mileage, cover_img, tags, status, audit_status) VALUES
(1, 1, '310100', '宝马 3系 2023款 325Li M运动', 1, 3, '沪A·D8888', 5, 1, 1, '2.0T', 399.00, 3000.00, 28000, '', '免费取消,不限里程,含基础保险', 1, 1),
(1, 1, '310100', '比亚迪 汉 EV 2024款 冠军版', 4, 6, '沪A·F6666', 5, 1, 2, 'CLTC 605km', 269.00, 2000.00, 15000, '', '新能源,免费取消,含基础保险', 1, 1),
(1, 2, '310100', '别克 GL8 2023款 陆尊', 6, 5, '沪A·G7777', 7, 1, 1, '2.0T', 499.00, 4000.00, 42000, '', '7座,商务接待,免费取消', 1, 1);

-- V5：车牌唯一（R-09）
-- 之前 plate_no 可为空且无唯一约束，两辆车可以同牌；业务代码已同步改为必填校验 + 捕获 DuplicateKeyException。
-- 存量数据先补占位值，再收紧列定义；若历史数据里存在重复车牌，下面的 ADD UNIQUE 会失败，需人工处理后再执行。

UPDATE car
   SET plate_no = CONCAT('待补-', id)
 WHERE plate_no IS NULL OR plate_no = '';

ALTER TABLE car
  MODIFY COLUMN plate_no VARCHAR(20) NOT NULL COMMENT '车牌（唯一索引 uk_plate；展示时脱敏）';

ALTER TABLE car
  ADD UNIQUE KEY uk_plate (plate_no);

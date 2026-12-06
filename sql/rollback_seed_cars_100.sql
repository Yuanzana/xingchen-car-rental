-- ============================================================
-- 回滚脚本：删除 seed_cars_100.sql 插入的 100 条测试车辆
-- 识别规则：merchant_id = 1 且 plate_no LIKE '沪A·T%'
-- 安全保护：若测试车辆已产生订单，脚本会中止并提示先处理订单
-- 使用：mysql -u root -p car_rental < sql/rollback_seed_cars_100.sql
-- ============================================================
USE car_rental;
SET NAMES utf8mb4;

DROP PROCEDURE IF EXISTS sp_rollback_car_seed_100;
DELIMITER $$
CREATE PROCEDURE sp_rollback_car_seed_100()
BEGIN
  DECLARE v_orders INT DEFAULT 0;
  DECLARE v_cars INT DEFAULT 0;
  DECLARE v_deleted INT DEFAULT 0;

  SELECT COUNT(*) INTO v_orders
    FROM rental_order o
    JOIN car c ON c.id = o.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  IF v_orders > 0 THEN
    SIGNAL SQLSTATE '45000'
      SET MESSAGE_TEXT = '回滚中止：测试车辆已有订单，请先处理或归档订单';
  END IF;

  SELECT COUNT(*) INTO v_cars
    FROM car
   WHERE merchant_id = 1 AND plate_no LIKE '沪A·T%';

  START TRANSACTION;

  -- 先清理所有可能引用测试车辆的从表数据，再删除车辆
  DELETE a FROM appointment a
    JOIN car c ON c.id = a.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE cc FROM car_calendar cc
    JOIN car c ON c.id = cc.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE ci FROM car_image ci
    JOIN car c ON c.id = ci.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE f FROM favorite f
    JOIN car c ON c.id = f.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE r FROM car_review r
    JOIN car c ON c.id = r.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE ub FROM user_behavior ub
    JOIN car c ON c.id = ub.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE rr FROM recommend_result rr
    JOIN car c ON c.id = rr.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE rp FROM report rp
    JOIN car c ON c.id = rp.car_id
   WHERE c.merchant_id = 1 AND c.plate_no LIKE '沪A·T%';

  DELETE FROM car
   WHERE merchant_id = 1 AND plate_no LIKE '沪A·T%';

  SET v_deleted = ROW_COUNT();
  COMMIT;

  SELECT v_cars AS matched_before, v_deleted AS deleted_rows;
END$$
DELIMITER ;

CALL sp_rollback_car_seed_100();
DROP PROCEDURE IF EXISTS sp_rollback_car_seed_100;

-- 回滚后核对：应为 0
SELECT COUNT(*) AS remaining_seed_cars
  FROM car WHERE merchant_id = 1 AND plate_no LIKE '沪A·T%';

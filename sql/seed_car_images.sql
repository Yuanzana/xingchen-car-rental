-- 车辆封面图：图片在 frontend/public/img/cars/ 下（车 id 1~3 来自 schema.sql，4~103 来自 seed_cars_100.sql）。
-- 有自己照片的车用自己的；同一车系共用一张；没有照片的车系借用同品牌、同车身类型的照片。
-- 在项目根目录执行：
--   tr -d '' < sql/seed_car_images.sql | docker exec -i car-rental-mysql sh -c 'export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"; mysql -uroot --default-character-set=utf8mb4 car_rental'

UPDATE car SET cover_img = '/img/cars/car-1.webp' WHERE id IN (1, 4, 5, 6, 7, 8, 9, 10, 11, 16, 17, 18, 19);
UPDATE car SET cover_img = '/img/cars/car-2.webp' WHERE id IN (2, 52, 53, 54, 55, 64, 65, 66, 67);
UPDATE car SET cover_img = '/img/cars/car-3.webp' WHERE id IN (3);
UPDATE car SET cover_img = '/img/cars/car-29.webp' WHERE id IN (12, 13, 14, 15, 28, 29, 30, 31);
UPDATE car SET cover_img = '/img/cars/car-20.webp' WHERE id IN (20, 21, 22, 23, 24, 25, 26, 27, 32, 33, 34, 35);
UPDATE car SET cover_img = '/img/cars/car-38.webp' WHERE id IN (36, 37, 38, 39, 40, 41, 42, 43);
UPDATE car SET cover_img = '/img/cars/car-47.webp' WHERE id IN (44, 45, 46, 47, 84, 85, 86, 87);
UPDATE car SET cover_img = '/img/cars/car-82.webp' WHERE id IN (48, 49, 50, 51, 76, 77, 78, 79, 80, 81, 82, 83, 92, 93, 94, 95, 96, 97, 98, 99);
UPDATE car SET cover_img = '/img/cars/car-56.webp' WHERE id IN (56, 57, 58, 59);
UPDATE car SET cover_img = '/img/cars/car-60.webp' WHERE id IN (60);
UPDATE car SET cover_img = '/img/cars/car-61.webp' WHERE id IN (61);
UPDATE car SET cover_img = '/img/cars/car-62.webp' WHERE id IN (62);
UPDATE car SET cover_img = '/img/cars/car-63.webp' WHERE id IN (63);
UPDATE car SET cover_img = '/img/cars/car-68.webp' WHERE id IN (68);
UPDATE car SET cover_img = '/img/cars/car-69.webp' WHERE id IN (69, 74);
UPDATE car SET cover_img = '/img/cars/car-70.webp' WHERE id IN (70);
UPDATE car SET cover_img = '/img/cars/car-71.webp' WHERE id IN (71);
UPDATE car SET cover_img = '/img/cars/car-72.webp' WHERE id IN (72);
UPDATE car SET cover_img = '/img/cars/car-73.webp' WHERE id IN (73);
UPDATE car SET cover_img = '/img/cars/car-75.webp' WHERE id IN (75);
UPDATE car SET cover_img = '/img/cars/car-91.webp' WHERE id IN (88, 89, 90, 91);
UPDATE car SET cover_img = '/img/cars/car-100.webp' WHERE id IN (100);
UPDATE car SET cover_img = '/img/cars/car-101.webp' WHERE id IN (101);
UPDATE car SET cover_img = '/img/cars/car-102.webp' WHERE id IN (102);
UPDATE car SET cover_img = '/img/cars/car-103.webp' WHERE id IN (103);

package com.carrental.merchant.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface MerchantMapper {

    @Select("""
            SELECT id, user_id AS userId, name, license_no AS licenseNo, license_img AS licenseImg,
                   legal_person AS legalPerson, contact_phone AS contactPhone, city_code AS cityCode,
                   address, intro, audit_status AS auditStatus, audit_remark AS auditRemark,
                   score, status, create_time AS createTime
              FROM merchant
             WHERE user_id = #{userId} AND deleted = 0
             LIMIT 1
            """)
    Map<String, Object> findByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id AS userId, name, audit_status AS auditStatus, status
              FROM merchant WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> findById(@Param("id") Long id);

    @Select("""
            SELECT id, name, city_code AS cityCode, address, lng, lat, phone,
                   open_time AS openTime, close_time AS closeTime, support_return AS supportReturn
              FROM store
             WHERE merchant_id = #{merchantId} AND status = 1
             ORDER BY id ASC
            """)
    List<Map<String, Object>> stores(@Param("merchantId") Long merchantId);

    @Insert("""
            INSERT INTO merchant(user_id, name, license_no, license_img, legal_person,
                                 contact_phone, city_code, address, intro, audit_status, status)
            VALUES(#{userId}, #{name}, #{licenseNo}, #{licenseImg}, #{legalPerson},
                   #{contactPhone}, #{cityCode}, #{address}, #{intro}, 0, 1)
            """)
    int insert(@Param("userId") Long userId, @Param("name") String name,
               @Param("licenseNo") String licenseNo, @Param("licenseImg") String licenseImg,
               @Param("legalPerson") String legalPerson, @Param("contactPhone") String contactPhone,
               @Param("cityCode") String cityCode, @Param("address") String address,
               @Param("intro") String intro);

    @Update("""
            UPDATE merchant SET name = #{name}, license_no = #{licenseNo}, legal_person = #{legalPerson},
                   contact_phone = #{contactPhone}, city_code = #{cityCode}, address = #{address},
                   intro = #{intro}, audit_status = 0, audit_remark = NULL
             WHERE id = #{id} AND deleted = 0
            """)
    int updateProfile(@Param("id") Long id, @Param("name") String name,
                      @Param("licenseNo") String licenseNo, @Param("legalPerson") String legalPerson,
                      @Param("contactPhone") String contactPhone, @Param("cityCode") String cityCode,
                      @Param("address") String address, @Param("intro") String intro);

    // ---------------- 车辆 ----------------

    @Select("""
            <script>
            SELECT c.id, c.title, c.category, c.plate_no AS plateNo, c.seat_num AS seatNum,
                   c.gearbox, c.energy, c.displacement, c.day_price AS dayPrice, c.deposit,
                   c.mileage, c.cover_img AS coverImg, c.tags, c.status, c.audit_status AS auditStatus,
                   c.audit_remark AS auditRemark, c.rent_count AS rentCount, c.create_time AS createTime,
                   s.name AS storeName
              FROM car c
              LEFT JOIN store s ON s.id = c.store_id
             WHERE c.deleted = 0 AND c.merchant_id = #{merchantId}
            <if test="status != null"> AND c.status = #{status} </if>
            <if test="keyword != null and keyword != ''">
               AND (c.title LIKE CONCAT('%', #{keyword}, '%') OR c.plate_no LIKE CONCAT('%', #{keyword}, '%'))
            </if>
             ORDER BY c.id DESC
            </script>
            """)
    IPage<Map<String, Object>> cars(Page<?> page, @Param("merchantId") Long merchantId,
                                    @Param("status") Integer status, @Param("keyword") String keyword);

    @Select("""
            SELECT c.id, c.merchant_id AS merchantId, c.store_id AS storeId, c.title, c.status,
                   c.audit_status AS auditStatus, c.day_price AS dayPrice, c.deposit
              FROM car c WHERE c.id = #{id} AND c.deleted = 0
            """)
    Map<String, Object> carOwner(@Param("id") Long id);

    @Insert("""
            INSERT INTO car(merchant_id, store_id, city_code, title, brand_id, series_id, category,
                            plate_no, seat_num, gearbox, energy, displacement, day_price, deposit,
                            mileage, register_date, insurance_expire, inspect_expire,
                            cover_img, description, tags, score, rent_count, status, audit_status)
            VALUES(#{c.merchantId}, #{c.storeId}, #{c.cityCode}, #{c.title}, #{c.brandId}, #{c.seriesId},
                   #{c.category}, #{c.plateNo}, #{c.seatNum}, #{c.gearbox}, #{c.energy}, #{c.displacement},
                   #{c.dayPrice}, #{c.deposit}, #{c.mileage}, #{c.registerDate}, #{c.insuranceExpire},
                   #{c.inspectExpire}, #{c.coverImg}, #{c.description}, #{c.tags}, 5.0, 0, 0, 0)
            """)
    int insertCar(@Param("c") Map<String, Object> car);

    @Update("""
            <script>
            UPDATE car
               SET title = #{c.title}, store_id = #{c.storeId}, city_code = #{c.cityCode},
                   brand_id = #{c.brandId}, series_id = #{c.seriesId}, category = #{c.category},
                   plate_no = #{c.plateNo}, seat_num = #{c.seatNum}, gearbox = #{c.gearbox},
                   energy = #{c.energy}, displacement = #{c.displacement}, day_price = #{c.dayPrice},
                   deposit = #{c.deposit}, mileage = #{c.mileage}, register_date = #{c.registerDate},
                   insurance_expire = #{c.insuranceExpire}, inspect_expire = #{c.inspectExpire},
                   cover_img = #{c.coverImg}, description = #{c.description}, tags = #{c.tags},
                   status = 0, audit_status = 0, audit_remark = NULL
             WHERE id = #{c.id} AND merchant_id = #{c.merchantId} AND deleted = 0
            </script>
            """)
    int updateCar(@Param("c") Map<String, Object> car);

    @Update("UPDATE car SET status = #{status} WHERE id = #{id} AND merchant_id = #{merchantId} AND deleted = 0 AND audit_status = 1")
    int updateCarStatus(@Param("id") Long id, @Param("merchantId") Long merchantId,
                        @Param("status") Integer status);

    @Select("SELECT LAST_INSERT_ID()")
    Long lastInsertId();

    @Insert("""
            <script>
            INSERT IGNORE INTO car_calendar(car_id, biz_date, status)
            VALUES
            <foreach collection="dates" item="d" separator=",">(#{carId}, #{d}, 0)</foreach>
            </script>
            """)
    int insertCalendarDays(@Param("carId") Long carId, @Param("dates") List<LocalDate> dates);

    @Update("""
            <script>
            UPDATE car_calendar
               SET status = #{status}
            <if test="price != null">, price = #{price}</if>
             WHERE car_id = #{carId} AND biz_date &gt;= #{from} AND biz_date &lt;= #{to}
               AND order_id IS NULL
            </script>
            """)
    int updateCalendarDays(@Param("carId") Long carId, @Param("from") LocalDate from,
                           @Param("to") LocalDate to, @Param("status") Integer status,
                           @Param("price") BigDecimal price);

    // ---------------- 订单 / 统计 ----------------

    @Select("""
            <script>
            SELECT o.order_no AS orderNo, o.car_title AS carTitle, o.start_time AS startTime,
                   o.end_time AS endTime, o.rent_days AS rentDays, o.total_amount AS totalAmount,
                   o.deposit_amount AS depositAmount, o.status, o.pickup_time AS pickupTime,
                   o.return_time AS returnTime, o.create_time AS createTime,
                   u.nickname AS userName, u.phone AS userPhone
              FROM rental_order o
              JOIN sys_user u ON u.id = o.user_id
             WHERE o.merchant_id = #{merchantId}
            <if test="status != null"> AND o.status = #{status} </if>
            <if test="keyword != null and keyword != ''">
               AND (o.order_no LIKE CONCAT('%', #{keyword}, '%')
                    OR o.car_title LIKE CONCAT('%', #{keyword}, '%')
                    OR u.nickname LIKE CONCAT('%', #{keyword}, '%'))
            </if>
             ORDER BY o.id DESC
            </script>
            """)
    IPage<Map<String, Object>> orders(Page<?> page, @Param("merchantId") Long merchantId,
                                      @Param("status") Integer status, @Param("keyword") String keyword);

    @Select("""
            SELECT COUNT(*) AS carCount,
                   COALESCE(SUM(status = 1), 0) AS onlineCarCount,
                   COALESCE(SUM(status = 2), 0) AS maintenanceCarCount
              FROM car WHERE merchant_id = #{merchantId} AND deleted = 0
            """)
    Map<String, Object> carStats(@Param("merchantId") Long merchantId);

    @Select("""
            SELECT COUNT(*) AS orderCount,
                   COALESCE(SUM(status = 10), 0) AS pendingPayCount,
                   COALESCE(SUM(status = 20), 0) AS pendingPickupCount,
                   COALESCE(SUM(status = 30), 0) AS rentingCount,
                   COALESCE(SUM(status = 50), 0) AS finishedCount,
                   COALESCE(SUM(CASE WHEN status IN (20,30,40,50) THEN total_amount ELSE 0 END), 0) AS revenue
              FROM rental_order WHERE merchant_id = #{merchantId}
            """)
    Map<String, Object> orderStats(@Param("merchantId") Long merchantId);

    @Select("""
            SELECT o.order_no AS orderNo, o.car_title AS carTitle, o.start_time AS startTime,
                   o.end_time AS endTime, o.total_amount AS totalAmount, o.status,
                   u.nickname AS userName, o.create_time AS createTime
              FROM rental_order o JOIN sys_user u ON u.id = o.user_id
             WHERE o.merchant_id = #{merchantId}
             ORDER BY o.id DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> recentOrders(@Param("merchantId") Long merchantId, @Param("limit") int limit);

    // ---------------- 预约 ----------------

    @Select("""
            <script>
            SELECT a.id, a.appoint_time AS appointTime, a.type, a.status, a.remark,
                   a.create_time AS createTime, a.car_id AS carId, c.title AS carTitle,
                   u.nickname AS userName, u.phone AS userPhone
              FROM appointment a
              JOIN car c ON c.id = a.car_id
              JOIN sys_user u ON u.id = a.user_id
             WHERE c.merchant_id = #{merchantId}
            <if test="status != null"> AND a.status = #{status} </if>
             ORDER BY a.id DESC
            </script>
            """)
    IPage<Map<String, Object>> appointments(Page<?> page, @Param("merchantId") Long merchantId,
                                            @Param("status") Integer status);

    @Update("UPDATE appointment SET status = #{status} WHERE id = #{id} AND status IN (0,1)")
    int updateAppointmentStatus(@Param("id") Long id, @Param("status") Integer status);

    @Select("SELECT a.id FROM appointment a JOIN car c ON c.id = a.car_id WHERE a.id = #{id} AND c.merchant_id = #{merchantId}")
    Long appointmentBelongsTo(@Param("id") Long id, @Param("merchantId") Long merchantId);
}

package com.carrental.car.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.carrental.car.dto.CarQuery;
import com.carrental.car.entity.Car;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface CarMapper extends BaseMapper<Car> {

    /**
     * 车辆搜索。若带租期，则排除该区间内已有占位的车辆（与 car_calendar 的占位口径一致：
     * 占用 [startDate, endDate) 的自然日）。
     */
    @Select("""
            <script>
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.gearbox, c.energy, c.category, c.tags,
                   c.score, c.rent_count AS rentCount, c.city_code AS cityCode,
                   s.name AS storeName
            FROM car c
            LEFT JOIN store s ON s.id = c.store_id
            WHERE c.deleted = 0 AND c.status = 1 AND c.audit_status = 1
            <if test="q.cityCode != null and q.cityCode != ''"> AND c.city_code = #{q.cityCode} </if>
            <if test="q.category != null"> AND c.category = #{q.category} </if>
            <if test="q.brandId != null"> AND c.brand_id = #{q.brandId} </if>
            <if test="q.gearbox != null"> AND c.gearbox = #{q.gearbox} </if>
            <if test="q.energy != null"> AND c.energy = #{q.energy} </if>
            <if test="q.minPrice != null"> AND c.day_price &gt;= #{q.minPrice} </if>
            <if test="q.maxPrice != null"> AND c.day_price &lt;= #{q.maxPrice} </if>
            <if test="q.seats != null"> AND c.seat_num &gt;= #{q.seats} </if>
            <if test="q.keyword != null and q.keyword != ''"> AND c.title LIKE CONCAT('%', #{q.keyword}, '%') </if>
            <if test="q.startDate != null and q.endDate != null">
              AND NOT EXISTS (
                SELECT 1 FROM car_calendar cc
                 WHERE cc.car_id = c.id AND cc.biz_date &gt;= #{q.startDate}
                   AND cc.biz_date &lt; #{q.endDate} AND cc.status &lt;&gt; 0)
            </if>
            <choose>
              <when test="q.sort == 'price,asc'">ORDER BY c.day_price ASC, c.id DESC</when>
              <when test="q.sort == 'price,desc'">ORDER BY c.day_price DESC, c.id DESC</when>
              <when test="q.sort == 'score,desc'">ORDER BY c.score DESC, c.id DESC</when>
              <otherwise>ORDER BY c.rent_count DESC, c.id DESC</otherwise>
            </choose>
            </script>
            """)
    IPage<Map<String, Object>> search(Page<?> page, @Param("q") CarQuery q);

    /** 公开详情：仅上架且审核通过，不返回车牌等敏感字段 */
    @Select("""
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.gearbox, c.energy, c.category, c.tags,
                   c.displacement, c.mileage, c.description, c.score, c.rent_count AS rentCount,
                   c.merchant_id AS merchantId, c.store_id AS storeId, c.city_code AS cityCode,
                   c.brand_id AS brandId, c.series_id AS seriesId,
                   c.register_date AS registerDate, c.insurance_expire AS insuranceExpire,
                   c.inspect_expire AS inspectExpire,
                   s.name AS storeName, s.address AS storeAddress
            FROM car c LEFT JOIN store s ON s.id = c.store_id
            WHERE c.id = #{id} AND c.deleted = 0
              AND c.status = 1 AND c.audit_status = 1
            """)
    Map<String, Object> publicDetail(@Param("id") Long id);

    /** 商户/内部使用：包含车牌与上下架状态，不受公开可见性限制 */
    @Select("""
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.gearbox, c.energy, c.category, c.tags,
                   c.displacement, c.mileage, c.description, c.score, c.rent_count AS rentCount,
                   c.merchant_id AS merchantId, c.store_id AS storeId, c.city_code AS cityCode,
                   c.brand_id AS brandId, c.series_id AS seriesId, c.plate_no AS plateNo,
                   c.register_date AS registerDate, c.insurance_expire AS insuranceExpire,
                   c.inspect_expire AS inspectExpire, c.status, c.audit_status AS auditStatus, c.audit_remark AS auditRemark,
                   s.name AS storeName, s.address AS storeAddress
            FROM car c LEFT JOIN store s ON s.id = c.store_id
            WHERE c.id = #{id} AND c.deleted = 0
            """)
    Map<String, Object> detail(@Param("id") Long id);

    /** 供 AI 工具使用：按城市 + 租期返回可租车辆（最多 5 条） */
    @Select("""
            <script>
            SELECT c.id, c.title, c.day_price AS dayPrice, c.seat_num AS seatNum,
                   c.category, c.tags, c.cover_img AS coverImg
            FROM car c
            WHERE c.deleted = 0 AND c.status = 1 AND c.audit_status = 1
            <if test="cityCode != null and cityCode != ''"> AND c.city_code = #{cityCode} </if>
            <if test="seats != null"> AND c.seat_num &gt;= #{seats} </if>
            <if test="maxPrice != null"> AND c.day_price &lt;= #{maxPrice} </if>
            <if test="startDate != null and endDate != null">
              AND NOT EXISTS (
                SELECT 1 FROM car_calendar cc
                 WHERE cc.car_id = c.id AND cc.biz_date &gt;= #{startDate}
                   AND cc.biz_date &lt; #{endDate} AND cc.status &lt;&gt; 0)
            </if>
            ORDER BY c.rent_count DESC, c.id DESC
            LIMIT 5
            </script>
            """)
    List<Map<String, Object>> availableForAi(@Param("cityCode") String cityCode,
                                             @Param("startDate") java.time.LocalDate startDate,
                                             @Param("endDate") java.time.LocalDate endDate,
                                             @Param("seats") Integer seats,
                                             @Param("maxPrice") java.math.BigDecimal maxPrice);

    @org.apache.ibatis.annotations.Update("UPDATE car SET rent_count = rent_count + 1 WHERE id = #{carId}")
    int increaseRentCount(@Param("carId") Long carId);
}

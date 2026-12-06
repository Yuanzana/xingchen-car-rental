package com.carrental.recommend.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface RecommendMapper {

    @Insert("""
            INSERT INTO user_behavior(user_id, car_id, behavior, weight)
            VALUES(#{userId}, #{carId}, #{behavior}, #{weight})
            """)
    int record(@Param("userId") Long userId, @Param("carId") Long carId,
               @Param("behavior") String behavior, @Param("weight") BigDecimal weight);

    @Select("""
            SELECT car_id AS carId, SUM(weight) AS weight
              FROM user_behavior WHERE user_id = #{userId}
             GROUP BY car_id
            """)
    List<Map<String, Object>> behaviors(@Param("userId") Long userId);

    @Select("""
            <script>
            SELECT DISTINCT user_id
              FROM user_behavior
             WHERE user_id &lt;&gt; #{userId}
               AND car_id IN
               <foreach collection="carIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Long> similarUsers(@Param("userId") Long userId, @Param("carIds") List<Long> carIds);

    @Select("""
            <script>
            SELECT user_id AS userId, car_id AS carId, SUM(weight) AS weight
              FROM user_behavior
             WHERE user_id IN
               <foreach collection="userIds" item="id" open="(" separator="," close=")">#{id}</foreach>
             GROUP BY user_id, car_id
            </script>
            """)
    List<Map<String, Object>> behaviorsOfUsers(@Param("userIds") List<Long> userIds);

    @Select("""
            <script>
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.category, c.tags, c.score, c.city_code AS cityCode
              FROM car c
             WHERE c.deleted = 0 AND c.status = 1 AND c.audit_status = 1
            <if test="cityCode != null and cityCode != ''"> AND c.city_code = #{cityCode} </if>
            <if test="excludeIds != null and excludeIds.size() > 0">
               AND c.id NOT IN
               <foreach collection="excludeIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </if>
             ORDER BY c.rent_count DESC, c.score DESC, c.id DESC
             LIMIT #{limit}
            </script>
            """)
    List<Map<String, Object>> popular(@Param("cityCode") String cityCode,
                                      @Param("excludeIds") List<Long> excludeIds,
                                      @Param("limit") int limit);

    @Select("""
            <script>
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.category, c.tags, c.score, c.city_code AS cityCode
              FROM car c
             WHERE c.deleted = 0 AND c.status = 1 AND c.audit_status = 1
               AND c.id IN
               <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>
            """)
    List<Map<String, Object>> byIds(@Param("ids") List<Long> ids);

    @Select("""
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.category, c.tags, c.score, c.city_code AS cityCode
              FROM car c
             WHERE c.deleted = 0 AND c.status = 1 AND c.audit_status = 1
               AND c.id <> #{carId}
               AND c.category = (SELECT category FROM car WHERE id = #{carId})
             ORDER BY ABS(c.day_price - (SELECT day_price FROM car WHERE id = #{carId})) ASC, c.rent_count DESC
             LIMIT #{limit}
            """)
    List<Map<String, Object>> similar(@Param("carId") Long carId, @Param("limit") int limit);

    /** 同车型没有候选时按价格接近度兜底，保证详情页不出现空白推荐 */
    @Select("""
            SELECT c.id, c.title, c.cover_img AS coverImg, c.day_price AS dayPrice, c.deposit,
                   c.seat_num AS seatNum, c.category, c.tags, c.score, c.city_code AS cityCode
              FROM car c
             WHERE c.deleted = 0 AND c.status = 1 AND c.audit_status = 1
               AND c.id <> #{carId}
             ORDER BY ABS(c.day_price - (SELECT day_price FROM car WHERE id = #{carId})) ASC,
                      c.rent_count DESC, c.id DESC
             LIMIT #{limit}
            """)
    List<Map<String, Object>> fallbackSimilar(@Param("carId") Long carId, @Param("limit") int limit);

    @Delete("DELETE FROM recommend_result WHERE user_id = #{userId}")
    int clearResults(@Param("userId") Long userId);

    @Insert("""
            INSERT INTO recommend_result(user_id, car_id, score, reason, batch_date)
            VALUES(#{userId}, #{carId}, #{score}, #{reason}, #{batchDate})
            """)
    int saveResult(@Param("userId") Long userId, @Param("carId") Long carId,
                   @Param("score") BigDecimal score, @Param("reason") String reason,
                   @Param("batchDate") LocalDate batchDate);
}

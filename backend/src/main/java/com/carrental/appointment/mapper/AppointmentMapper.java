package com.carrental.appointment.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface AppointmentMapper {

    /** 同一辆车同一时段（前后 1 小时）已有待确认/已确认预约则视为冲突 */
    @Select("""
            SELECT COUNT(*) FROM appointment
             WHERE car_id = #{carId} AND status IN (0, 1)
               AND appoint_time BETWEEN DATE_SUB(#{time}, INTERVAL 1 HOUR)
                                    AND DATE_ADD(#{time}, INTERVAL 1 HOUR)
            """)
    int conflict(@Param("carId") Long carId, @Param("time") LocalDateTime time);

    @Insert("""
            INSERT INTO appointment(user_id, car_id, store_id, appoint_time, type, status, remark)
            VALUES(#{userId}, #{carId}, #{storeId}, #{appointTime}, #{type}, 0, #{remark})
            """)
    int insert(@Param("userId") Long userId, @Param("carId") Long carId,
               @Param("storeId") Long storeId, @Param("appointTime") LocalDateTime appointTime,
               @Param("type") Integer type, @Param("remark") String remark);

    @Select("SELECT LAST_INSERT_ID()")
    Long lastInsertId();

    @Select("""
            SELECT a.id, a.car_id AS carId, c.title AS carTitle, c.cover_img AS coverImg,
                   a.store_id AS storeId, s.name AS storeName, a.appoint_time AS appointTime,
                   a.type, a.status, a.remark, a.create_time AS createTime
              FROM appointment a
              JOIN car c ON c.id = a.car_id
              LEFT JOIN store s ON s.id = a.store_id
             WHERE a.user_id = #{userId}
             ORDER BY a.id DESC
            """)
    List<Map<String, Object>> listMine(@Param("userId") Long userId);

    @Select("SELECT user_id AS userId, status FROM appointment WHERE id = #{id}")
    Map<String, Object> owner(@Param("id") Long id);

    @Update("UPDATE appointment SET status = 3 WHERE id = #{id} AND user_id = #{userId} AND status IN (0, 1)")
    int cancel(@Param("id") Long id, @Param("userId") Long userId);
}

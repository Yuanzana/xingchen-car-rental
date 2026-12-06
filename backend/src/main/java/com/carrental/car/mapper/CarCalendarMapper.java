package com.carrental.car.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.carrental.car.entity.CarCalendar;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 车辆日历。并发控制口径（docs/01 §9）：
 * 1) 先补齐缺失日期（INSERT IGNORE，唯一索引兜底）
 * 2) 再条件更新 status=0 → 2 占位，受影响行数必须等于租期天数
 * 说明：文档原文用 INSERT ... ON DUPLICATE KEY UPDATE 后校验 affectedRows，
 * 但 MySQL 对"更新已有行"返回 2，行数校验会失真，故拆成两条语句实现同一语义。
 */
@Mapper
public interface CarCalendarMapper extends BaseMapper<CarCalendar> {

    @Insert("""
            <script>
            INSERT IGNORE INTO car_calendar (car_id, biz_date, status)
            VALUES
            <foreach collection="dates" item="d" separator=",">
                (#{carId}, #{d}, 0)
            </foreach>
            </script>
            """)
    int insertMissing(@Param("carId") Long carId, @Param("dates") List<LocalDate> dates);

    /** 占位：仅当该天为可租(0)时置为锁定(2)，返回实际占用天数 */
    @Update("""
            UPDATE car_calendar
               SET status = 2, order_id = #{orderId}
             WHERE car_id = #{carId}
               AND biz_date >= #{start} AND biz_date < #{end}
               AND status = 0
            """)
    int occupy(@Param("carId") Long carId,
               @Param("orderId") Long orderId,
               @Param("start") LocalDate start,
               @Param("end") LocalDate end);

    /** 支付成功：锁定 → 已租 */
    @Update("UPDATE car_calendar SET status = 1 WHERE order_id = #{orderId} AND status = 2")
    int confirmRented(@Param("orderId") Long orderId);

    /** 取消/超时：释放档期 */
    @Update("UPDATE car_calendar SET status = 0, order_id = NULL WHERE order_id = #{orderId}")
    int release(@Param("orderId") Long orderId);

    /**
     * 还车完成：只释放今天及以后的档期。
     * 历史日期保留 status=1 作为出租记录；提前还车时未来日期必须重新可租。
     */
    @Update("""
            UPDATE car_calendar SET status = 0, order_id = NULL
             WHERE order_id = #{orderId} AND biz_date >= CURDATE()
            """)
    int releaseFuture(@Param("orderId") Long orderId);

    @Select("""
            SELECT biz_date AS bizDate, status, price
              FROM car_calendar
             WHERE car_id = #{carId} AND biz_date >= #{from} AND biz_date <= #{to}
             ORDER BY biz_date
            """)
    List<Map<String, Object>> range(@Param("carId") Long carId,
                                    @Param("from") LocalDate from,
                                    @Param("to") LocalDate to);
}

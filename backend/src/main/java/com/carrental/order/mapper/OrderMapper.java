package com.carrental.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.carrental.order.entity.RentalOrder;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface OrderMapper extends BaseMapper<RentalOrder> {

    @Select("SELECT * FROM rental_order WHERE order_no = #{orderNo} LIMIT 1")
    RentalOrder findByNo(@Param("orderNo") String orderNo);

    /** 行锁：资金类操作先锁订单，串行化同一订单的并发请求 */
    @Select("SELECT * FROM rental_order WHERE order_no = #{orderNo} LIMIT 1 FOR UPDATE")
    RentalOrder findByNoForUpdate(@Param("orderNo") String orderNo);

    @Select("SELECT * FROM rental_order WHERE id = #{id} LIMIT 1 FOR UPDATE")
    RentalOrder findByIdForUpdate(@Param("id") Long id);

    /** 下单前锁用户行：同一用户的待支付订单数量校验串行执行，并发下单也绕不过上限 */
    @Select("SELECT id FROM sys_user WHERE id = #{userId} LIMIT 1 FOR UPDATE")
    Long lockUser(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM rental_order WHERE user_id = #{userId} AND status = 10")
    long countUnpaidByUser(@Param("userId") Long userId);

    // ---------- 条件状态流转：影响行数必须为 1 ----------

    @Update("""
            UPDATE rental_order SET status = 20, pay_type = #{payType}, pay_time = #{payTime}
             WHERE id = #{id} AND status = 10
            """)
    int markPaid(@Param("id") Long id, @Param("payType") int payType,
                 @Param("payTime") LocalDateTime payTime);

    @Update("""
            UPDATE rental_order SET status = 60, cancel_reason = #{reason}
             WHERE id = #{id} AND status = 10
            """)
    int cancelUnpaid(@Param("id") Long id, @Param("reason") String reason);

    @Update("""
            UPDATE rental_order SET status = 70, cancel_reason = #{reason}
             WHERE id = #{id} AND status = #{from}
            """)
    int markRefunding(@Param("id") Long id, @Param("from") int from,
                      @Param("reason") String reason);

    @Update("UPDATE rental_order SET status = 80 WHERE id = #{id} AND status = 70")
    int markRefunded(@Param("id") Long id);

    @Update("""
            UPDATE rental_order SET status = 30, pickup_time = #{pickupTime},
                   remark = COALESCE(#{remark}, remark)
             WHERE id = #{id} AND status = 20
            """)
    int markPickedUp(@Param("id") Long id, @Param("pickupTime") LocalDateTime pickupTime,
                     @Param("remark") String remark);

    @Update("""
            UPDATE rental_order SET status = 40, return_time = #{returnTime},
                   return_mileage = #{returnMileage}, remark = COALESCE(#{remark}, remark)
             WHERE id = #{id} AND status = 30
            """)
    int markPendingReturn(@Param("id") Long id, @Param("returnTime") LocalDateTime returnTime,
                          @Param("returnMileage") Integer returnMileage,
                          @Param("remark") String remark);

    @Update("UPDATE rental_order SET status = 50 WHERE id = #{id} AND status IN (40, 90)")
    int markFinished(@Param("id") Long id);

    /**
     * 资金操作幂等键：同一订单的同一操作只能成功一次。
     * 与行锁配合，防御重复支付/重复退款。
     */
    @Insert("""
            INSERT IGNORE INTO order_money_op(order_id, op, amount)
            VALUES(#{orderId}, #{op}, #{amount})
            """)
    int claimMoneyOp(@Param("orderId") Long orderId, @Param("op") String op,
                     @Param("amount") BigDecimal amount);

    /** 我的订单：关联 car 带出车辆封面与车型分类（carCover / carCategory），列表展示车辆图片用 */
    @Select("""
            <script>
            SELECT o.*, c.cover_img AS carCover, c.category AS carCategory
              FROM rental_order o LEFT JOIN car c ON c.id = o.car_id
             WHERE o.user_id = #{userId}
            <if test="status != null"> AND o.status = #{status} </if>
             ORDER BY o.id DESC LIMIT #{limit}
            </script>
            """)
    List<RentalOrder> findByUser(@Param("userId") Long userId,
                                 @Param("status") Integer status,
                                 @Param("limit") int limit);

    /** 超时未支付订单（供定时任务扫描） */
    @Select("""
            SELECT * FROM rental_order
             WHERE status = 10 AND create_time < #{before}
             ORDER BY id ASC LIMIT 100
            """)
    List<RentalOrder> findTimeoutUnpaid(@Param("before") LocalDateTime before);
}

package com.carrental.order.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.Map;

@Mapper
public interface ContractMapper {

    /** 订单当前有效的合同：同一订单改期 / 续租后会有多个版本，取最新一条 */
    @Select("""
            SELECT id, contract_no AS contractNo, order_id AS orderId, user_id AS userId,
                   content, sign_name AS signName, sign_time AS signTime, status
              FROM contract WHERE order_id = #{orderId}
             ORDER BY id DESC LIMIT 1
            """)
    Map<String, Object> findByOrder(@Param("orderId") Long orderId);

    @Select("SELECT COUNT(*) FROM contract WHERE order_id = #{orderId}")
    int countByOrder(@Param("orderId") Long orderId);

    /** 改期 / 续租后原合同里的租期与金额已过期：整体作废（保留签署记录），新版本由 OrderService.contract 生成 */
    @Update("UPDATE contract SET status = 2 WHERE order_id = #{orderId} AND status IN (0, 1)")
    int voidByOrder(@Param("orderId") Long orderId);

    @Insert("""
            INSERT INTO contract(contract_no, order_id, user_id, content, status)
            VALUES(#{contractNo}, #{orderId}, #{userId}, #{content}, 0)
            """)
    int insert(@Param("contractNo") String contractNo, @Param("orderId") Long orderId,
               @Param("userId") Long userId, @Param("content") String content);

    @Update("""
            UPDATE contract SET sign_name = #{signName}, sign_time = #{signTime}, sign_ip = #{signIp}, status = 1
             WHERE order_id = #{orderId} AND status = 0
            """)
    int sign(@Param("orderId") Long orderId, @Param("signName") String signName,
             @Param("signTime") LocalDateTime signTime, @Param("signIp") String signIp);
}

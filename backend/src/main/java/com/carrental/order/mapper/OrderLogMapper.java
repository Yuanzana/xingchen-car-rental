package com.carrental.order.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface OrderLogMapper {

    @Insert("""
            INSERT INTO order_status_log(order_id, from_status, to_status, operator_id, operator_type, reason)
            VALUES(#{orderId}, #{from}, #{to}, #{operatorId}, #{operatorType}, #{reason})
            """)
    int insert(@Param("orderId") Long orderId,
               @Param("from") Integer from,
               @Param("to") Integer to,
               @Param("operatorId") Long operatorId,
               @Param("operatorType") String operatorType,
               @Param("reason") String reason);

    @Select("""
            SELECT from_status AS fromStatus, to_status AS toStatus, operator_type AS operatorType,
                   reason, create_time AS createTime
              FROM order_status_log WHERE order_id = #{orderId} ORDER BY id ASC
            """)
    List<Map<String, Object>> timeline(@Param("orderId") Long orderId);
}

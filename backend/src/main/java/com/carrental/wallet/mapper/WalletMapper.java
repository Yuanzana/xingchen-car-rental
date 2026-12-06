package com.carrental.wallet.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 钱包：余额与流水双写；所有扣减都用 UPDATE ... WHERE 余额充足 保证原子性。
 */
@Mapper
public interface WalletMapper {

    @Select("SELECT id, balance, frozen FROM wallet WHERE user_id = #{userId} LIMIT 1")
    Map<String, Object> find(@Param("userId") Long userId);

    @Insert("INSERT IGNORE INTO wallet(user_id, balance, frozen) VALUES(#{userId}, 0, 0)")
    int initIfAbsent(@Param("userId") Long userId);

    @Update("UPDATE wallet SET balance = balance - #{amount} WHERE user_id = #{userId} AND balance >= #{amount}")
    int deduct(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    @Update("UPDATE wallet SET balance = balance + #{amount} WHERE user_id = #{userId}")
    int add(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    /** 冻结押金：可用余额 → 冻结金额（同一个钱包内部划转，不产生支出） */
    @Update("""
            UPDATE wallet SET balance = balance - #{amount}, frozen = frozen + #{amount}
             WHERE user_id = #{userId} AND balance >= #{amount}
            """)
    int freeze(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    /** 解冻押金：冻结金额 → 可用余额 */
    @Update("""
            UPDATE wallet SET frozen = frozen - #{amount}, balance = balance + #{amount}
             WHERE user_id = #{userId} AND frozen >= #{amount}
            """)
    int unfreeze(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    @Insert("""
            INSERT INTO wallet_flow(user_id, type, amount, balance_after, biz_type, biz_id, remark)
            VALUES(#{userId}, #{type}, #{amount},
                   (SELECT balance FROM (SELECT balance FROM wallet WHERE user_id = #{userId}) t),
                   #{bizType}, #{bizId}, #{remark})
            """)
    int addFlow(@Param("userId") Long userId,
                @Param("type") int type,
                @Param("amount") BigDecimal amount,
                @Param("bizType") String bizType,
                @Param("bizId") Long bizId,
                @Param("remark") String remark);

    @Select("""
            SELECT type, amount, balance_after AS balanceAfter, biz_type AS bizType,
                   biz_id AS bizId, remark, create_time AS createTime
              FROM wallet_flow WHERE user_id = #{userId} ORDER BY id DESC LIMIT #{limit}
            """)
    List<Map<String, Object>> flows(@Param("userId") Long userId, @Param("limit") int limit);
}

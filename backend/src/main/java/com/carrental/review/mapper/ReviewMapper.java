package com.carrental.review.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.Map;

@Mapper
public interface ReviewMapper {

    @Select("SELECT id FROM car_review WHERE order_id = #{orderId} LIMIT 1")
    Long findByOrder(@Param("orderId") Long orderId);

    @Insert("""
            INSERT INTO car_review(order_id, car_id, user_id, score, content, images, status)
            VALUES(#{orderId}, #{carId}, #{userId}, #{score}, #{content}, #{images}, 1)
            """)
    int insert(@Param("orderId") Long orderId, @Param("carId") Long carId,
               @Param("userId") Long userId, @Param("score") Integer score,
               @Param("content") String content, @Param("images") String images);

    @Select("""
            SELECT r.id, r.score, r.content, r.images, r.reply, r.create_time AS createTime,
                   COALESCE(u.nickname, CONCAT('用户', r.user_id)) AS nickname
              FROM car_review r LEFT JOIN sys_user u ON u.id = r.user_id
             WHERE r.car_id = #{carId} AND r.status = 1
             ORDER BY r.id DESC
            """)
    IPage<Map<String, Object>> listByCar(Page<?> page, @Param("carId") Long carId);

    @Select("SELECT COALESCE(AVG(score), 5.0) FROM car_review WHERE car_id = #{carId} AND status = 1")
    BigDecimal avgScore(@Param("carId") Long carId);

    @Update("UPDATE car SET score = #{score} WHERE id = #{carId}")
    int updateCarScore(@Param("carId") Long carId, @Param("score") BigDecimal score);
}

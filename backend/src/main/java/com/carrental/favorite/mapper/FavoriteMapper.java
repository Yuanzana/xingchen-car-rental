package com.carrental.favorite.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface FavoriteMapper {

    @Select("SELECT id FROM favorite WHERE user_id = #{userId} AND car_id = #{carId} LIMIT 1")
    Long find(@Param("userId") Long userId, @Param("carId") Long carId);

    @Insert("INSERT IGNORE INTO favorite(user_id, car_id) VALUES(#{userId}, #{carId})")
    int insert(@Param("userId") Long userId, @Param("carId") Long carId);

    @Delete("DELETE FROM favorite WHERE user_id = #{userId} AND car_id = #{carId}")
    int delete(@Param("userId") Long userId, @Param("carId") Long carId);

    @Select("""
            SELECT f.car_id AS carId, f.create_time AS createTime, c.title, c.cover_img AS coverImg,
                   c.day_price AS dayPrice, c.deposit, c.seat_num AS seatNum, c.category, c.tags,
                   c.score, c.city_code AS cityCode
              FROM favorite f JOIN car c ON c.id = f.car_id
             WHERE f.user_id = #{userId} AND c.deleted = 0
             ORDER BY f.id DESC
            """)
    List<Map<String, Object>> list(@Param("userId") Long userId);

    @Select("SELECT car_id AS carId FROM favorite WHERE user_id = #{userId}")
    List<Long> carIds(@Param("userId") Long userId);
}

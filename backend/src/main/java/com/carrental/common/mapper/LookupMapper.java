package com.carrental.common.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface LookupMapper {

    @Select("SELECT config_key AS k, config_value AS v FROM sys_config WHERE encrypted = 0")
    List<Map<String, Object>> publicConfigs();

    /** 单个配置值（运行期策略，如 AI 日限额）；不存在返回 null */
    @Select("SELECT config_value FROM sys_config WHERE config_key = #{key} LIMIT 1")
    String configValue(@Param("key") String key);

    @Select("SELECT id, name, logo, initial FROM car_brand ORDER BY sort ASC, id ASC")
    List<Map<String, Object>> brands();

    @Select("""
            <script>
            SELECT id, name, city_code AS cityCode, address, lng, lat, phone,
                   support_return AS supportReturn
              FROM store
             WHERE status = 1
            <if test="cityCode != null and cityCode != ''"> AND city_code = #{cityCode} </if>
             ORDER BY id ASC
            </script>
            """)
    List<Map<String, Object>> stores(@Param("cityCode") String cityCode);

    @Select("SELECT id, name, price, coverage FROM insurance_package WHERE status = 1 ORDER BY sort ASC, id ASC")
    List<Map<String, Object>> insurances();

    @Select("SELECT price FROM insurance_package WHERE id = #{id} AND status = 1")
    java.math.BigDecimal insurancePrice(@Param("id") Long id);
}

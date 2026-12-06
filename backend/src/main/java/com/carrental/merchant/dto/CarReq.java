package com.carrental.merchant.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 车商发布/编辑车辆的入参；所有金额与状态都由服务端校验 */
public record CarReq(
        String title,
        Long storeId,
        String cityCode,
        Long brandId,
        Long seriesId,
        Integer category,
        String plateNo,
        Integer seatNum,
        Integer gearbox,
        Integer energy,
        String displacement,
        BigDecimal dayPrice,
        BigDecimal deposit,
        Integer mileage,
        LocalDate registerDate,
        LocalDate insuranceExpire,
        LocalDate inspectExpire,
        String coverImg,
        String description,
        String tags) {
}

package com.carrental.order.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PriceCalculatorTest {

    @Test
    void 三天全险加异地还车() {
        PriceCalculator.Quote q = PriceCalculator.calc(
                new BigDecimal("399.00"), new BigDecimal("50.00"), 3,
                true, new BigDecimal("100.00"), BigDecimal.ZERO);
        assertEquals(new BigDecimal("1197.00"), q.rentAmount());
        assertEquals(new BigDecimal("150.00"), q.insuranceAmount());
        assertEquals(new BigDecimal("100.00"), q.oneWayFee());
        assertEquals(new BigDecimal("1447.00"), q.totalAmount());
    }

    @Test
    void 优惠不会把总额算成负数() {
        PriceCalculator.Quote q = PriceCalculator.calc(
                new BigDecimal("100.00"), BigDecimal.ZERO, 1,
                false, null, new BigDecimal("500.00"));
        assertEquals(0, q.totalAmount().signum());
    }

    @Test
    void 日历单日价参与计价() {
        // 三天里有一天按日历价 199 计、两天按日租金 399 计：租金 997，保险与异地费口径不变
        PriceCalculator.Quote q = PriceCalculator.calcRent(
                new BigDecimal("997.00"), new BigDecimal("50.00"), 3,
                true, new BigDecimal("100.00"), BigDecimal.ZERO);
        assertEquals(new BigDecimal("997.00"), q.rentAmount());
        assertEquals(new BigDecimal("150.00"), q.insuranceAmount());
        assertEquals(new BigDecimal("1247.00"), q.totalAmount());
    }

    @Test
    void 两种计价入口在租金相同时结果一致() {
        PriceCalculator.Quote byDay = PriceCalculator.calc(
                new BigDecimal("399.00"), new BigDecimal("50.00"), 3,
                true, new BigDecimal("100.00"), BigDecimal.ZERO);
        PriceCalculator.Quote byRent = PriceCalculator.calcRent(
                new BigDecimal("1197.00"), new BigDecimal("50.00"), 3,
                true, new BigDecimal("100.00"), BigDecimal.ZERO);
        assertEquals(byDay, byRent);
    }

    @Test
    void 租期非法直接拒绝() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> PriceCalculator.calc(BigDecimal.TEN, BigDecimal.ZERO, 0, false, null, null));
    }
}

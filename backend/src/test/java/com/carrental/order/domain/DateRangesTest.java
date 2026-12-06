package com.carrental.order.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DateRangesTest {

    @Test
    void 跨两天占用两天() {
        List<java.time.LocalDate> days = DateRanges.occupiedDays(
                LocalDateTime.of(2026, 12, 10, 10, 0),
                LocalDateTime.of(2026, 12, 12, 10, 0));
        assertEquals(2, days.size());
        assertEquals("2026-12-10", days.get(0).toString());
        assertEquals("2026-12-11", days.get(1).toString());
    }

    @Test
    void 当日租按一天() {
        assertEquals(1, DateRanges.rentDays(
                LocalDateTime.of(2026, 12, 10, 9, 0),
                LocalDateTime.of(2026, 12, 10, 18, 0)));
    }

    @Test
    void 还车早于取车报错() {
        assertThrows(IllegalArgumentException.class, () -> DateRanges.rentDays(
                LocalDateTime.of(2026, 12, 12, 10, 0),
                LocalDateTime.of(2026, 12, 10, 10, 0)));
    }

    @Test
    void 取车时间早于当前报错() {
        assertThrows(IllegalArgumentException.class, () -> DateRanges.validateRentalWindow(
                LocalDateTime.now().minusDays(1),
                LocalDateTime.now().plusDays(2)));
    }

    @Test
    void 租期超过九十天报错() {
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        assertThrows(IllegalArgumentException.class,
                () -> DateRanges.validateRentalWindow(start, start.plusDays(91)));
    }

    @Test
    void 合法租期通过校验() {
        LocalDateTime start = LocalDateTime.now().plusDays(1);
        DateRanges.validateRentalWindow(start, start.plusDays(3));
    }

    @Test
    void 同日搜索的占用过滤要覆盖当天() {
        java.time.LocalDate day = java.time.LocalDate.of(2026, 12, 10);
        // 同日取还：结束日按开始日 + 1 处理，否则过滤条件为空
        assertEquals(day.plusDays(1), DateRanges.occupancyEnd(day, day));
        // 跨天租期：结束日不占用，保持原值
        assertEquals(day.plusDays(2), DateRanges.occupancyEnd(day, day.plusDays(2)));
        org.junit.jupiter.api.Assertions.assertNull(DateRanges.occupancyEnd(null, null));
    }
}

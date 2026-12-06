package com.carrental.order.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 租期与占位口径：占用 [取车日, 还车日) 的自然日。
 * 例：12-10 10:00 取、12-12 10:00 还 → 占 12-10、12-11 两天，租金按 2 天计。
 * 当日租（同一天取还）按 1 天计，占 1 天。
 */
public final class DateRanges {

    public static final int MAX_RENTAL_DAYS = 90;

    private DateRanges() {
    }

    /**
     * 下单/改期统一校验：取车时间不能早于当前（允许 15 分钟容差），租期不超过 90 天。
     */
    public static void validateRentalWindow(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("租期不能为空");
        }
        if (start.isBefore(LocalDateTime.now().minusMinutes(15))) {
            throw new IllegalArgumentException("取车时间不能早于当前时间");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("还车时间必须晚于取车时间");
        }
        if (occupiedDays(start, end).size() > MAX_RENTAL_DAYS) {
            throw new IllegalArgumentException("单次租期最长 " + MAX_RENTAL_DAYS + " 天");
        }
    }

    public static List<LocalDate> occupiedDays(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new IllegalArgumentException("租期不能为空");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("还车时间必须晚于取车时间");
        }
        LocalDate s = start.toLocalDate();
        LocalDate e = end.toLocalDate();
        if (!e.isAfter(s)) {
            e = s.plusDays(1);
        }
        return s.datesUntil(e).toList();
    }

    public static int rentDays(LocalDateTime start, LocalDateTime end) {
        return occupiedDays(start, end).size();
    }

    /**
     * 搜索时的占用过滤区间结束日（不含）。占用口径是 [取车日, 还车日)，
     * 但同日取还时还车日就是取车日，直接使用会让 biz_date < 结束日 的条件为空，
     * 当天已被占用的车辆也会出现在搜索结果里，所以此时按取车日 + 1 处理。
     */
    public static LocalDate occupancyEnd(LocalDate start, LocalDate end) {
        if (start != null && start.equals(end)) {
            return end.plusDays(1);
        }
        return end;
    }

    /** MyBatis 返回 Map 时 DATE 列的类型取决于驱动，统一转成 LocalDate */
    public static LocalDate toLocalDate(Object value) {
        if (value instanceof LocalDate d) {
            return d;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return LocalDate.parse(value.toString());
    }
}

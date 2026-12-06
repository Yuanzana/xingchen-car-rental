package com.carrental.car.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.carrental.car.dto.CarQuery;
import com.carrental.car.entity.Car;
import com.carrental.car.mapper.CarCalendarMapper;
import com.carrental.car.mapper.CarMapper;
import com.carrental.common.BizException;
import com.carrental.common.PageResult;
import com.carrental.order.domain.DateRanges;
import com.carrental.recommend.service.RecommendService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CarService {

    private static final int MAX_CALENDAR_DAYS = 90;

    private final CarMapper carMapper;
    private final CarCalendarMapper calendarMapper;
    private final RecommendService recommendService;

    public CarService(CarMapper carMapper, CarCalendarMapper calendarMapper,
                      RecommendService recommendService) {
        this.carMapper = carMapper;
        this.calendarMapper = calendarMapper;
        this.recommendService = recommendService;
    }

    public PageResult<Map<String, Object>> search(CarQuery q) {
        if (q.getPage() < 1) q.setPage(1);
        if (q.getSize() < 1 || q.getSize() > 50) q.setSize(10);
        // 同日取还时结束日按开始日 + 1 天参与占用过滤，否则 biz_date < 结束日 的条件为空，当天已占用的车辆也会被列出
        if (q.getStartDate() != null) {
            q.setEndDate(DateRanges.occupancyEnd(q.getStartDate(), q.getEndDate()));
        }
        Page<Map<String, Object>> page = new Page<>(q.getPage(), q.getSize());
        IPage<Map<String, Object>> result = carMapper.search(page, q);
        return new PageResult<>(result.getRecords(), result.getTotal(), q.getPage(), q.getSize());
    }

    public Map<String, Object> detail(Long id) {
        Map<String, Object> car = carMapper.publicDetail(id);
        if (car == null) {
            throw new BizException("车辆不存在");
        }
        return car;
    }

    /** 详情页浏览行为：登录用户记录 view 埋点，供协同过滤使用；未登录不记录 */
    public Map<String, Object> detailForUser(Long id, Long userId) {
        Map<String, Object> car = detail(id);
        if (userId != null) {
            recommendService.record(userId, id, "view", 1);
        }
        return car;
    }

    /** 价格日历：库里没有记录的日期视为可租（status=0），价格取车辆日租金。只对公开可见的车辆返回（R-21） */
    public List<Map<String, Object>> calendar(Long carId, LocalDate from, LocalDate to) {
        // 公开详情口径：下架 / 待审 / 被驳回的车不给看日历，避免被枚举
        Map<String, Object> publicCar = carMapper.publicDetail(carId);
        if (publicCar == null) {
            throw new BizException("车辆不存在");
        }
        BigDecimal dayPrice = publicCar.get("dayPrice") == null ? BigDecimal.ZERO
                : new BigDecimal(publicCar.get("dayPrice").toString());
        if (from == null) from = LocalDate.now();
        if (to == null) to = from.plusDays(29);
        if (to.isBefore(from)) {
            throw new BizException("结束日期不能早于开始日期");
        }
        if (from.plusDays(MAX_CALENDAR_DAYS).isBefore(to)) {
            throw new BizException("查询区间不能超过 " + MAX_CALENDAR_DAYS + " 天");
        }

        Map<LocalDate, Map<String, Object>> existing = new HashMap<>();
        for (Map<String, Object> row : calendarMapper.range(carId, from, to)) {
            existing.put(toLocalDate(row.get("bizDate")), row);
        }

        List<Map<String, Object>> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            Map<String, Object> row = existing.get(d);
            Map<String, Object> item = new HashMap<>();
            item.put("bizDate", d.toString());
            item.put("status", row == null ? 0 : ((Number) row.get("status")).intValue());
            Object price = row == null ? null : row.get("price");
            BigDecimal p = price == null ? dayPrice : new BigDecimal(price.toString());
            item.put("price", p);
            days.add(item);
        }
        return days;
    }

    private LocalDate toLocalDate(Object v) {
        if (v instanceof LocalDate d) return d;
        if (v instanceof java.sql.Date sd) return sd.toLocalDate();
        return LocalDate.parse(v.toString());
    }
}

package com.carrental.recommend.service;

import com.carrental.recommend.mapper.RecommendMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 基于用户的协同过滤（UserCF）。
 * 相似度采用共同行为车辆的权重累加；候选分数 = Σ(相似用户相似度 × 其行为权重)。
 * 数据不足时降级为热门车型，保证首页永远有结果。
 * <p>
 * 权重做了上限压缩：user_behavior 是逐行追加的，浏览次数会随时间无限累积，
 * 不封顶时 score 会超出 recommend_result.score 的精度导致整个接口 500（R-05）。
 */
@Service
public class RecommendService {

    /** 单个用户对单辆车的累计权重上限（约等于 50 次浏览 / 10 次收藏 / 10 次下单） */
    private static final double MAX_WEIGHT = 50d;
    /** 写库前的分数上限，保证落在 DECIMAL(12,4) 范围内 */
    private static final double MAX_SCORE = 9999d;
    private static final Logger log = LoggerFactory.getLogger(RecommendService.class);

    private final RecommendMapper recommendMapper;

    public RecommendService(RecommendMapper recommendMapper) {
        this.recommendMapper = recommendMapper;
    }

    /** 行为埋点：属于"锦上添花"的数据，失败不能影响详情页 / 下单主流程 */
    @Transactional
    public void record(Long userId, Long carId, String behavior, double weight) {
        if (userId == null || carId == null) {
            return;
        }
        try {
            recommendMapper.record(userId, carId, behavior, BigDecimal.valueOf(weight));
        } catch (Exception e) {
            log.warn("行为埋点写入失败 user={} car={} behavior={}: {}", userId, carId, behavior, e.toString());
        }
    }

    @Transactional
    public List<Map<String, Object>> home(Long userId, String cityCode, int limit) {
        int size = Math.min(Math.max(limit, 1), 12);
        List<Map<String, Object>> mine = recommendMapper.behaviors(userId);
        Map<Long, Double> myWeight = new HashMap<>();
        for (Map<String, Object> row : mine) {
            myWeight.put(asLong(row.get("carId")), Math.min(asDouble(row.get("weight")), MAX_WEIGHT));
        }
        List<Long> myCars = new ArrayList<>(myWeight.keySet());

        if (!myCars.isEmpty()) {
            List<Long> similarUsers = recommendMapper.similarUsers(userId, myCars);
            if (!similarUsers.isEmpty()) {
                List<Map<String, Object>> rows = recommendMapper.behaviorsOfUsers(similarUsers);
                Map<Long, Double> similarity = new HashMap<>();
                for (Map<String, Object> row : rows) {
                    Long carId = asLong(row.get("carId"));
                    if (myWeight.containsKey(carId)) {
                        similarity.merge(asLong(row.get("userId")), myWeight.get(carId), Double::sum);
                    }
                }
                similarity.replaceAll((u, w) -> Math.min(w, MAX_WEIGHT));
                Map<Long, Double> scores = new HashMap<>();
                for (Map<String, Object> row : rows) {
                    Long carId = asLong(row.get("carId"));
                    if (myWeight.containsKey(carId)) {
                        continue;
                    }
                    double sim = similarity.getOrDefault(asLong(row.get("userId")), 0d);
                    if (sim > 0) {
                        scores.merge(carId, sim * asDouble(row.get("weight")), Double::sum);
                    }
                }
                if (!scores.isEmpty()) {
                    List<Long> ids = scores.entrySet().stream()
                            .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
                            .limit(size)
                            .map(Map.Entry::getKey)
                            .toList();
                    List<Map<String, Object>> cars = orderByIds(recommendMapper.byIds(ids), ids);
                    for (Map<String, Object> car : cars) {
                        double score = Math.min(round(scores.getOrDefault(asLong(car.get("id")), 0d)), MAX_SCORE);
                        car.put("score", score);
                        car.put("reason", "和你口味相近的用户也在看");
                    }
                    // 推荐结果落库只是缓存，失败不能拖垮首页接口
                    try {
                        persist(userId, cars);
                    } catch (Exception e) {
                        log.warn("推荐结果落库失败 userId={}: {}", userId, e.toString());
                    }
                    if (!cars.isEmpty()) {
                        return cars;
                    }
                }
            }
        }
        return popular(cityCode, myCars, size);
    }

    public List<Map<String, Object>> similar(Long carId, int limit) {
        int size = Math.min(Math.max(limit, 1), 8);
        List<Map<String, Object>> list = recommendMapper.similar(carId, size);
        return list.isEmpty() ? recommendMapper.fallbackSimilar(carId, size) : list;
    }

    private List<Map<String, Object>> popular(String cityCode, List<Long> excludeIds, int size) {
        List<Map<String, Object>> list = recommendMapper.popular(cityCode, excludeIds, size);
        if (list.isEmpty() && !excludeIds.isEmpty()) {
            list = recommendMapper.popular(cityCode, List.of(), size);
        }
        for (Map<String, Object> car : list) {
            car.put("reason", "近期热门车型");
        }
        return list;
    }

    private void persist(Long userId, List<Map<String, Object>> cars) {
        recommendMapper.clearResults(userId);
        for (Map<String, Object> car : cars) {
            recommendMapper.saveResult(userId, asLong(car.get("id")),
                    BigDecimal.valueOf(asDouble(car.get("score"))), String.valueOf(car.get("reason")),
                    LocalDate.now());
        }
    }

    private List<Map<String, Object>> orderByIds(List<Map<String, Object>> cars, List<Long> ids) {
        Map<Long, Map<String, Object>> map = new HashMap<>();
        for (Map<String, Object> car : cars) {
            map.put(asLong(car.get("id")), car);
        }
        List<Map<String, Object>> ordered = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            Map<String, Object> car = map.get(id);
            if (car != null) {
                ordered.add(car);
            }
        }
        ordered.sort(Comparator.comparingInt(c -> ids.indexOf(asLong(c.get("id")))));
        return ordered;
    }

    private Long asLong(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private double asDouble(Object value) {
        return value == null ? 0d : ((Number) value).doubleValue();
    }

    private double round(double value) {
        return Math.round(value * 10000d) / 10000d;
    }
}

package com.carrental.favorite.service;

import com.carrental.car.entity.Car;
import com.carrental.car.mapper.CarMapper;
import com.carrental.common.BizException;
import com.carrental.favorite.mapper.FavoriteMapper;
import com.carrental.recommend.service.RecommendService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class FavoriteService {

    private final FavoriteMapper favoriteMapper;
    private final CarMapper carMapper;
    private final RecommendService recommendService;

    public FavoriteService(FavoriteMapper favoriteMapper, CarMapper carMapper,
                           RecommendService recommendService) {
        this.favoriteMapper = favoriteMapper;
        this.carMapper = carMapper;
        this.recommendService = recommendService;
    }

    @Transactional
    public Map<String, Object> toggle(Long userId, Long carId) {
        Car car = carMapper.selectById(carId);
        if (car == null || (car.getDeleted() != null && car.getDeleted() == 1)) {
            throw new BizException("车辆不存在");
        }
        boolean favorited;
        if (favoriteMapper.find(userId, carId) != null) {
            favoriteMapper.delete(userId, carId);
            favorited = false;
        } else {
            favoriteMapper.insert(userId, carId);
            favorited = true;
            recommendService.record(userId, carId, "favorite", 3);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("favorited", favorited);
        return data;
    }

    public List<Map<String, Object>> list(Long userId) {
        return favoriteMapper.list(userId);
    }

    public boolean isFavorite(Long userId, Long carId) {
        return favoriteMapper.find(userId, carId) != null;
    }
}

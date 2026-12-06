package com.carrental.favorite.controller;

import com.carrental.common.R;
import com.carrental.favorite.service.FavoriteService;
import com.carrental.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @PostMapping("/{carId}")
    public R<Map<String, Object>> toggle(@PathVariable Long carId) {
        return R.ok(favoriteService.toggle(UserContext.currentId(), carId));
    }

    @GetMapping
    public R<List<Map<String, Object>>> list() {
        return R.ok(favoriteService.list(UserContext.currentId()));
    }

    @GetMapping("/{carId}/status")
    public R<Map<String, Object>> status(@PathVariable Long carId) {
        return R.ok(Map.of("favorited", favoriteService.isFavorite(UserContext.currentId(), carId)));
    }
}

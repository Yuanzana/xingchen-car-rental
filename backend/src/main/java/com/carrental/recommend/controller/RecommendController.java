package com.carrental.recommend.controller;

import com.carrental.common.R;
import com.carrental.recommend.service.RecommendService;
import com.carrental.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RecommendController {

    private final RecommendService recommendService;

    public RecommendController(RecommendService recommendService) {
        this.recommendService = recommendService;
    }

    @GetMapping("/recommend/home")
    public R<List<Map<String, Object>>> home(@RequestParam(required = false) String cityCode,
                                             @RequestParam(defaultValue = "6") int limit) {
        return R.ok(recommendService.home(UserContext.currentId(), cityCode, limit));
    }

    @GetMapping("/recommend/similar")
    public R<List<Map<String, Object>>> similar(@RequestParam Long carId,
                                                @RequestParam(defaultValue = "4") int limit) {
        return R.ok(recommendService.similar(carId, limit));
    }

    @GetMapping("/cars/{id}/similar")
    public R<List<Map<String, Object>>> carSimilar(@PathVariable Long id,
                                                   @RequestParam(defaultValue = "4") int limit) {
        return R.ok(recommendService.similar(id, limit));
    }
}

package com.carrental.common.controller;

import com.carrental.common.R;
import com.carrental.common.mapper.LookupMapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
public class PublicController {

    private final LookupMapper lookupMapper;

    public PublicController(LookupMapper lookupMapper) {
        this.lookupMapper = lookupMapper;
    }

    @GetMapping("/api/health")
    public R<Map<String, Object>> health() {
        Map<String, Object> data = new HashMap<>();
        data.put("status", "UP");
        data.put("service", "car-rental-backend");
        return R.ok(data);
    }

    @GetMapping("/api/public/config")
    public R<Map<String, String>> config() {
        Map<String, String> map = new HashMap<>();
        for (Map<String, Object> row : lookupMapper.publicConfigs()) {
            map.put(String.valueOf(row.get("k")), row.get("v") == null ? "" : String.valueOf(row.get("v")));
        }
        return R.ok(map);
    }

    @GetMapping("/api/public/brands")
    public R<List<Map<String, Object>>> brands() {
        return R.ok(lookupMapper.brands());
    }

    @GetMapping("/api/public/stores")
    public R<List<Map<String, Object>>> stores(@RequestParam(required = false) String cityCode) {
        return R.ok(lookupMapper.stores(cityCode));
    }

    @GetMapping("/api/public/insurance")
    public R<List<Map<String, Object>>> insurance() {
        return R.ok(lookupMapper.insurances());
    }
}

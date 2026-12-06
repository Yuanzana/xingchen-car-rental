package com.carrental.car.controller;

import com.carrental.car.dto.CarQuery;
import com.carrental.car.service.CarService;
import com.carrental.common.PageResult;
import com.carrental.common.R;
import com.carrental.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cars")
public class CarController {

    private final CarService carService;

    public CarController(CarService carService) {
        this.carService = carService;
    }

    @GetMapping
    public R<PageResult<Map<String, Object>>> search(CarQuery query) {
        return R.ok(carService.search(query));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        return R.ok(carService.detailForUser(id, UserContext.currentIdOrNull()));
    }

    @GetMapping("/{id}/calendar")
    public R<List<Map<String, Object>>> calendar(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return R.ok(carService.calendar(id, from, to));
    }
}

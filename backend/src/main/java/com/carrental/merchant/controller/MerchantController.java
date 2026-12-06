package com.carrental.merchant.controller;

import com.carrental.common.PageResult;
import com.carrental.common.R;
import com.carrental.merchant.dto.CarReq;
import com.carrental.merchant.service.MerchantService;
import com.carrental.security.UserContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/merchant")
public class MerchantController {

    private final MerchantService merchantService;

    public MerchantController(MerchantService merchantService) {
        this.merchantService = merchantService;
    }

    public record ApplyReq(@Size(max = 50) String name, @Size(max = 50) String licenseNo,
                           @Size(max = 255) String licenseImg, @Size(max = 30) String legalPerson,
                           @Size(max = 20) String contactPhone, @Size(max = 20) String cityCode,
                           @Size(max = 255) String address, @Size(max = 1000) String intro) {
    }

    public record StatusReq(Integer status) {
    }

    public record CalendarReq(LocalDate from, LocalDate to, BigDecimal price, Integer status) {
    }

    public record PickupReq(@Min(0) Integer mileage) {
    }

    public record ReturnReq(@Min(0) Integer returnMileage, @Size(max = 255) String remark) {
    }

    public record AppointmentStatusReq(Integer status) {
    }

    public record AiReq(Long carId) {
    }

    @PostMapping("/apply")
    public R<Map<String, Object>> apply(@Valid @RequestBody ApplyReq req) {
        return R.ok(merchantService.apply(UserContext.currentId(), req.name(), req.licenseNo(),
                req.licenseImg(), req.legalPerson(), req.contactPhone(), req.cityCode(),
                req.address(), req.intro()));
    }

    @GetMapping("/profile")
    public R<Map<String, Object>> profile() {
        return R.ok(merchantService.profile(UserContext.currentId()));
    }

    @GetMapping("/dashboard")
    public R<Map<String, Object>> dashboard() {
        return R.ok(merchantService.dashboard(UserContext.currentId()));
    }

    @GetMapping("/cars")
    public R<PageResult<Map<String, Object>>> cars(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size,
                                                   @RequestParam(required = false) Integer status,
                                                   @RequestParam(required = false) String keyword) {
        return R.ok(merchantService.cars(UserContext.currentId(), page, size, status, keyword));
    }

    @PostMapping("/cars")
    public R<Map<String, Object>> createCar(@RequestBody CarReq req) {
        return R.ok(merchantService.createCar(UserContext.currentId(), req));
    }

    @GetMapping("/cars/{id}")
    public R<Map<String, Object>> carDetail(@PathVariable Long id) {
        return R.ok(merchantService.carDetail(UserContext.currentId(), id));
    }

    @PutMapping("/cars/{id}")
    public R<Map<String, Object>> updateCar(@PathVariable Long id, @RequestBody CarReq req) {
        return R.ok(merchantService.updateCar(UserContext.currentId(), id, req));
    }

    @PutMapping("/cars/{id}/status")
    public R<Void> changeCarStatus(@PathVariable Long id, @RequestBody StatusReq req) {
        merchantService.changeCarStatus(UserContext.currentId(), id, req.status());
        return R.ok();
    }

    @PostMapping("/cars/{id}/calendar")
    public R<Map<String, Object>> setCalendar(@PathVariable Long id, @RequestBody CalendarReq req) {
        return R.ok(merchantService.setCalendar(UserContext.currentId(), id, req.from(), req.to(),
                req.price(), req.status()));
    }

    @GetMapping("/orders")
    public R<PageResult<Map<String, Object>>> orders(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "10") int size,
                                                     @RequestParam(required = false) Integer status,
                                                     @RequestParam(required = false) String keyword) {
        return R.ok(merchantService.orders(UserContext.currentId(), page, size, status, keyword));
    }

    @PutMapping("/orders/{orderNo}/pickup")
    public R<Map<String, Object>> pickup(@PathVariable String orderNo,
                                         @Valid @RequestBody(required = false) PickupReq req) {
        return R.ok(merchantService.pickup(UserContext.currentId(), orderNo,
                req == null ? null : req.mileage()));
    }

    @PutMapping("/orders/{orderNo}/return")
    public R<Map<String, Object>> returnCar(@PathVariable String orderNo,
                                            @Valid @RequestBody(required = false) ReturnReq req) {
        return R.ok(merchantService.returnCar(UserContext.currentId(), orderNo,
                req == null ? null : req.returnMileage(), req == null ? null : req.remark()));
    }

    @GetMapping("/appointments")
    public R<PageResult<Map<String, Object>>> appointments(@RequestParam(defaultValue = "1") int page,
                                                           @RequestParam(defaultValue = "20") int size,
                                                           @RequestParam(required = false) Integer status) {
        return R.ok(merchantService.appointments(UserContext.currentId(), page, size, status));
    }

    @PutMapping("/appointments/{id}/status")
    public R<Void> updateAppointment(@PathVariable Long id, @RequestBody AppointmentStatusReq req) {
        merchantService.updateAppointment(UserContext.currentId(), id, req.status());
        return R.ok();
    }

    @PostMapping("/ai/description")
    public R<Map<String, Object>> aiDescription(@RequestBody AiReq req) {
        return R.ok(merchantService.aiDescription(UserContext.currentId(), req.carId()));
    }
}

package com.carrental.order.controller;

import com.carrental.common.R;
import com.carrental.order.entity.RentalOrder;
import com.carrental.order.service.OrderService;
import com.carrental.review.service.ReviewService;
import com.carrental.security.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final ReviewService reviewService;

    public OrderController(OrderService orderService, ReviewService reviewService) {
        this.orderService = orderService;
        this.reviewService = reviewService;
    }

    public record CreateReq(@NotNull Long carId,
                            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
                            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,
                            Long insuranceId,
                            Long returnStoreId) {
    }

    public record PayReq(int payType) {
    }

    public record CancelReq(@Size(max = 200, message = "取消原因不能超过 200 字") String reason) {
    }

    public record ChangeTimeReq(@NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
                                @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
    }

    public record RenewReq(@NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime) {
    }

    public record SignReq(@Size(max = 50, message = "签署人姓名不能超过 50 字") String signName) {
    }

    public record ReviewReq(@NotNull @Min(1) @Max(5) Integer score,
                            @Size(max = 1000, message = "评价内容不能超过 1000 字") String content,
                            @Size(max = 255) String images) {
    }

    @PostMapping("/preview")
    public R<Map<String, Object>> preview(@Valid @RequestBody CreateReq req) {
        return R.ok(orderService.preview(
                new OrderService.CreateCmd(req.carId(), req.startTime(), req.endTime(),
                        req.insuranceId(), req.returnStoreId())));
    }

    @PostMapping
    public R<Map<String, Object>> create(@Valid @RequestBody CreateReq req) {
        return R.ok(orderService.create(UserContext.currentId(),
                new OrderService.CreateCmd(req.carId(), req.startTime(), req.endTime(),
                        req.insuranceId(), req.returnStoreId())));
    }

    @GetMapping("/my")
    public R<List<RentalOrder>> my(@RequestParam(required = false) Integer status,
                                   @RequestParam(defaultValue = "20") int limit) {
        return R.ok(orderService.listMine(UserContext.currentId(), status, limit));
    }

    @GetMapping("/{orderNo}")
    public R<Map<String, Object>> detail(@PathVariable String orderNo) {
        return R.ok(orderService.detail(UserContext.currentId(), orderNo));
    }

    @PostMapping("/{orderNo}/pay")
    public R<Map<String, Object>> pay(@PathVariable String orderNo, @RequestBody(required = false) PayReq req) {
        int payType = req == null ? 1 : req.payType();
        return R.ok(orderService.pay(UserContext.currentId(), orderNo, payType));
    }

    @PutMapping("/{orderNo}/cancel")
    public R<Map<String, Object>> cancel(@PathVariable String orderNo,
                                         @Valid @RequestBody(required = false) CancelReq req) {
        String reason = req == null || req.reason() == null ? "用户取消" : req.reason();
        return R.ok(orderService.cancel(UserContext.currentId(), orderNo, reason));
    }

    @PutMapping("/{orderNo}/change-time")
    public R<Map<String, Object>> changeTime(@PathVariable String orderNo,
                                             @Valid @RequestBody ChangeTimeReq req) {
        return R.ok(orderService.changeTime(UserContext.currentId(), orderNo,
                req.startTime(), req.endTime()));
    }

    @PutMapping("/{orderNo}/renew")
    public R<Map<String, Object>> renew(@PathVariable String orderNo,
                                        @Valid @RequestBody RenewReq req) {
        return R.ok(orderService.renew(UserContext.currentId(), orderNo, req.endTime()));
    }

    /** 续租试算：只读，返回新增天数与应付金额，供前端确认后再调用 /renew（R-06） */
    @PostMapping("/{orderNo}/renew/preview")
    public R<Map<String, Object>> renewPreview(@PathVariable String orderNo,
                                               @Valid @RequestBody RenewReq req) {
        return R.ok(orderService.renewPreview(UserContext.currentId(), orderNo, req.endTime()));
    }

    @GetMapping("/{orderNo}/contract")
    public R<Map<String, Object>> contract(@PathVariable String orderNo) {
        return R.ok(orderService.contract(UserContext.currentId(), orderNo));
    }

    @PostMapping("/{orderNo}/contract/sign")
    public R<Map<String, Object>> signContract(@PathVariable String orderNo,
                                               @Valid @RequestBody SignReq req,
                                               HttpServletRequest request) {
        return R.ok(orderService.signContract(UserContext.currentId(), orderNo,
                req.signName(), request.getRemoteAddr()));
    }

    @PostMapping("/{orderNo}/review")
    public R<Map<String, Object>> review(@PathVariable String orderNo,
                                         @Valid @RequestBody ReviewReq req) {
        return R.ok(reviewService.submit(UserContext.currentId(), orderNo, req.score(),
                req.content(), req.images()));
    }
}

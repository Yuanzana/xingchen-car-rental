package com.carrental.ai.controller;

import com.carrental.ai.mapper.AiLogMapper;
import com.carrental.ai.mapper.KbMapper;
import com.carrental.car.mapper.CarMapper;
import com.carrental.car.service.CarService;
import com.carrental.common.R;
import com.carrental.order.domain.DateRanges;
import com.carrental.order.domain.OrderStateMachine;
import com.carrental.order.entity.RentalOrder;
import com.carrental.order.service.OrderService;
import com.carrental.security.UserContext;
import com.carrental.wallet.service.WalletService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 服务回调入口。身份只从内部 JWT 的 sub 取（InternalAuthFilter 已校验），
 * 不接受任何请求参数传 userId。
 */
@RestController
@RequestMapping("/internal")
public class InternalController {

    private final CarMapper carMapper;
    private final CarService carService;
    private final OrderService orderService;
    private final WalletService walletService;
    private final AiLogMapper aiLogMapper;
    private final KbMapper kbMapper;

    public InternalController(CarMapper carMapper, CarService carService, OrderService orderService,
                              WalletService walletService, AiLogMapper aiLogMapper, KbMapper kbMapper) {
        this.carMapper = carMapper;
        this.carService = carService;
        this.orderService = orderService;
        this.walletService = walletService;
        this.aiLogMapper = aiLogMapper;
        this.kbMapper = kbMapper;
    }

    /** 供 AI 服务重建向量索引：全量分块 */
    @GetMapping("/kb/chunks")
    public R<List<Map<String, Object>>> kbChunks() {
        return R.ok(kbMapper.allChunks());
    }

    @GetMapping("/cars/available")
    public R<List<Map<String, Object>>> available(
            @RequestParam(required = false) String cityCode,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required = false) Integer seats,
            @RequestParam(required = false) BigDecimal maxPrice) {
        // 与搜索同一口径：同日取还时结束日按开始日 + 1 天过滤，否则当天已占用的车辆也会被返回
        return R.ok(carMapper.availableForAi(cityCode, start,
                DateRanges.occupancyEnd(start, end), seats, maxPrice));
    }

    @GetMapping("/cars/{id}")
    public R<Map<String, Object>> carDetail(@PathVariable Long id) {
        return R.ok(carService.detail(id));
    }

    @GetMapping("/orders")
    public R<List<Map<String, Object>>> orders(@RequestParam(required = false) Integer status,
                                               @RequestParam(defaultValue = "3") int limit) {
        Long userId = UserContext.internal().userId();
        List<Map<String, Object>> data = new ArrayList<>();
        for (RentalOrder o : orderService.listMine(userId, status, limit)) {
            Map<String, Object> item = new HashMap<>();
            item.put("orderNo", o.getOrderNo());
            item.put("carTitle", o.getCarTitle());
            item.put("startTime", o.getStartTime());
            item.put("endTime", o.getEndTime());
            item.put("totalAmount", o.getTotalAmount());
            item.put("status", o.getStatus());
            item.put("statusLabel", OrderStateMachine.label(o.getStatus()));
            data.add(item);
        }
        return R.ok(data);
    }

    @GetMapping("/orders/{orderNo}")
    public R<Map<String, Object>> orderDetail(@PathVariable String orderNo) {
        return R.ok(orderService.detail(UserContext.internal().userId(), orderNo));
    }

    @GetMapping("/wallet")
    public R<Map<String, Object>> wallet() {
        return R.ok(walletService.balance(UserContext.internal().userId()));
    }

    public record ToolLogReq(String sessionId, String toolName, String args,
                             boolean success, int costMs, String errorMsg) {
    }

    @PostMapping("/ai/tool-log")
    public R<Void> toolLog(@RequestBody ToolLogReq req) {
        UserContext.InternalPrincipal p = UserContext.internal();
        aiLogMapper.insertToolLog(
                req.sessionId() == null ? "unknown" : req.sessionId(),
                p.userId(), req.toolName(), req.args(),
                req.success() ? 1 : 0, req.costMs(), req.errorMsg());
        return R.ok();
    }
}

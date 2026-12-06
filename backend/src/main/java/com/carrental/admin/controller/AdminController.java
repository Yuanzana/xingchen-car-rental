package com.carrental.admin.controller;

import com.carrental.admin.service.AdminService;
import com.carrental.common.PageResult;
import com.carrental.common.R;
import com.carrental.security.UserContext;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    public record AuditReq(Integer status, String remark) {
    }

    public record RefundReq(String reason) {
    }

    public record UserStatusReq(Integer status) {
    }

    public record PasswordReq(String password) {
    }

    public record KbDocReq(String title, String category, String content, String version) {
    }

    public record SearchTestReq(String question, Integer topK) {
    }

    public record ConfigReq(String key, String value) {
    }

    public record StoreReq(Long merchantId, String name, String cityCode, String address,
                           BigDecimal lng, BigDecimal lat, String phone,
                           String openTime, String closeTime, Integer supportReturn, Integer status) {
    }

    // ---------------- 看板 ----------------

    @GetMapping("/dashboard/overview")
    public R<Map<String, Object>> overview() {
        return R.ok(adminService.overview());
    }

    @GetMapping("/dashboard/trend")
    public R<List<Map<String, Object>>> trend(@RequestParam(defaultValue = "30") int days) {
        return R.ok(adminService.trend(days));
    }

    @GetMapping("/dashboard/category")
    public R<List<Map<String, Object>>> category() {
        return R.ok(adminService.category());
    }

    @GetMapping("/dashboard/city")
    public R<List<Map<String, Object>>> city() {
        return R.ok(adminService.city());
    }

    @GetMapping("/dashboard/ai")
    public R<Map<String, Object>> ai() {
        return R.ok(adminService.aiDashboard());
    }

    // ---------------- 审核 ----------------

    @GetMapping("/merchants")
    public R<PageResult<Map<String, Object>>> merchants(@RequestParam(defaultValue = "1") int page,
                                                        @RequestParam(defaultValue = "10") int size,
                                                        @RequestParam(required = false) Integer auditStatus) {
        return R.ok(adminService.merchants(page, size, auditStatus));
    }

    @PutMapping("/merchants/{id}/audit")
    public R<Void> auditMerchant(@PathVariable Long id, @RequestBody AuditReq req) {
        adminService.auditMerchant(id, req.status(), req.remark());
        return R.ok();
    }

    @GetMapping("/cars")
    public R<PageResult<Map<String, Object>>> cars(@RequestParam(defaultValue = "1") int page,
                                                   @RequestParam(defaultValue = "10") int size,
                                                   @RequestParam(required = false) Integer auditStatus,
                                                   @RequestParam(required = false) String keyword) {
        return R.ok(adminService.cars(page, size, auditStatus, keyword));
    }

    @PutMapping("/cars/{id}/audit")
    public R<Void> auditCar(@PathVariable Long id, @RequestBody AuditReq req) {
        adminService.auditCar(id, req.status(), req.remark());
        return R.ok();
    }

    // ---------------- 订单 / 用户 ----------------

    @GetMapping("/orders")
    public R<PageResult<Map<String, Object>>> orders(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "10") int size,
                                                     @RequestParam(required = false) Integer status,
                                                     @RequestParam(required = false) String keyword) {
        return R.ok(adminService.orders(page, size, status, keyword));
    }

    @PutMapping("/orders/{orderNo}/refund")
    public R<Map<String, Object>> refund(@PathVariable String orderNo,
                                         @RequestBody(required = false) RefundReq req) {
        return R.ok(adminService.refund(orderNo, req == null ? null : req.reason()));
    }

    @GetMapping("/users")
    public R<PageResult<Map<String, Object>>> users(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(required = false) String role,
                                                    @RequestParam(required = false) String keyword) {
        return R.ok(adminService.users(page, size, role, keyword));
    }

    @PutMapping("/users/{id}/status")
    public R<Void> updateUserStatus(@PathVariable Long id, @RequestBody UserStatusReq req) {
        adminService.updateUserStatus(id, req.status());
        return R.ok();
    }

    @PutMapping("/users/{id}/password")
    public R<Map<String, Object>> resetPassword(@PathVariable Long id, @RequestBody(required = false) PasswordReq req) {
        return R.ok(adminService.resetPassword(id, req == null ? null : req.password()));
    }

    // ---------------- 知识库 ----------------

    @GetMapping("/kb/docs")
    public R<PageResult<Map<String, Object>>> kbDocs(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return R.ok(adminService.kbDocs(page, size));
    }

    @PostMapping("/kb/docs")
    public R<Map<String, Object>> createKbDoc(@RequestBody KbDocReq req) {
        return R.ok(adminService.createKbDoc(req.title(), req.category(), req.content(),
                req.version(), UserContext.currentId()));
    }

    @PostMapping("/kb/{docId}/rebuild")
    public R<Map<String, Object>> rebuildKbDoc(@PathVariable Long docId) {
        return R.ok(adminService.rebuildKbDoc(docId, UserContext.currentId()));
    }

    @PostMapping("/kb/search-test")
    public R<Map<String, Object>> searchTest(@RequestBody SearchTestReq req) {
        return R.ok(adminService.searchTest(UserContext.currentId(), req.question(),
                req.topK() == null ? 4 : req.topK()));
    }

    @DeleteMapping("/kb/{docId}")
    public R<Map<String, Object>> deleteKbDoc(@PathVariable Long docId) {
        return R.ok(adminService.deleteKbDoc(docId, UserContext.currentId()));
    }

    // ---------------- 配置 / 网点 ----------------

    @GetMapping("/config")
    public R<List<Map<String, Object>>> configs() {
        return R.ok(adminService.configs());
    }

    @PutMapping("/config")
    public R<Void> updateConfig(@RequestBody ConfigReq req) {
        adminService.updateConfig(req.key(), req.value());
        return R.ok();
    }

    @GetMapping("/stores")
    public R<PageResult<Map<String, Object>>> stores(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return R.ok(adminService.stores(page, size));
    }

    @PostMapping("/stores")
    public R<Void> createStore(@RequestBody StoreReq req) {
        adminService.createStore(req.merchantId(), req.name(), req.cityCode(), req.address(),
                req.lng(), req.lat(), req.phone(), req.openTime(), req.closeTime(), req.supportReturn());
        return R.ok();
    }

    @PutMapping("/stores/{id}")
    public R<Void> updateStore(@PathVariable Long id, @RequestBody StoreReq req) {
        adminService.updateStore(id, req.name(), req.cityCode(), req.address(), req.lng(), req.lat(),
                req.phone(), req.openTime(), req.closeTime(), req.supportReturn(), req.status());
        return R.ok();
    }
}

package com.carrental.wallet.controller;

import com.carrental.common.R;
import com.carrental.security.UserContext;
import com.carrental.wallet.service.WalletService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    public record RechargeReq(BigDecimal amount) {
    }

    @GetMapping
    public R<Map<String, Object>> balance() {
        return R.ok(walletService.balance(UserContext.currentId()));
    }

    @GetMapping("/flows")
    public R<List<Map<String, Object>>> flows(@RequestParam(defaultValue = "20") int limit) {
        return R.ok(walletService.flows(UserContext.currentId(), limit));
    }

    @PostMapping("/recharge")
    public R<Map<String, Object>> recharge(@RequestBody(required = false) RechargeReq req) {
        return R.ok(walletService.recharge(UserContext.currentId(), req == null ? null : req.amount()));
    }

    @PostMapping("/withdraw")
    public R<Map<String, Object>> withdraw(@RequestBody(required = false) RechargeReq req) {
        return R.ok(walletService.withdraw(UserContext.currentId(), req == null ? null : req.amount()));
    }
}

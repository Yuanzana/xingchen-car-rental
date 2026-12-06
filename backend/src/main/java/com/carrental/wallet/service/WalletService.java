package com.carrental.wallet.service;

import com.carrental.common.BizException;
import com.carrental.wallet.mapper.WalletMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class WalletService {

    private final WalletMapper walletMapper;

    public WalletService(WalletMapper walletMapper) {
        this.walletMapper = walletMapper;
    }

    public Map<String, Object> balance(Long userId) {
        walletMapper.initIfAbsent(userId);
        Map<String, Object> row = walletMapper.find(userId);
        Map<String, Object> data = new HashMap<>();
        data.put("balance", row.get("balance"));
        data.put("frozen", row.get("frozen"));
        return data;
    }

    public List<Map<String, Object>> flows(Long userId, int limit) {
        return walletMapper.flows(userId, Math.min(Math.max(limit, 1), 50));
    }

    @Transactional
    public Map<String, Object> recharge(Long userId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BizException("充值金额必须大于 0");
        }
        // 单笔上限 10 万：防止把 DECIMAL(12,2) 的余额列撑爆、以及把"模拟充值"当成刷钱入口（R-19）
        if (amount.compareTo(new BigDecimal("100000")) > 0) {
            throw new BizException("单笔充值不能超过 100000 元");
        }
        if (amount.scale() > 2) {
            throw new BizException("金额最多保留两位小数");
        }
        walletMapper.initIfAbsent(userId);
        walletMapper.add(userId, amount);
        walletMapper.addFlow(userId, 1, amount, "RECHARGE", null, "模拟充值");
        return balance(userId);
    }

    /** 模拟提现：只能提可用余额，冻结押金不可提 */
    @Transactional
    public Map<String, Object> withdraw(Long userId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BizException("提现金额必须大于 0");
        }
        walletMapper.initIfAbsent(userId);
        if (walletMapper.deduct(userId, amount) == 0) {
            throw new BizException("可用余额不足");
        }
        walletMapper.addFlow(userId, 6, amount.negate(), "WITHDRAW", null, "模拟提现");
        return balance(userId);
    }
}

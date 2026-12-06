package com.carrental.ai.service;

import com.carrental.common.BizException;
import com.carrental.common.ErrorCode;
import com.carrental.common.mapper.LookupMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * AI 调用限流：按用户 + 分钟/天 两个窗口计数。
 * Redis 不可用时 fail-open，避免因为缓存故障导致 AI 功能整体不可用。
 * <p>
 * 计数用 SET NX EX + INCR 两步保证"第一次计数"与"设置过期"是原子的，
 * 不会在进程意外退出时留下永不过期的 key（R-22）。
 * 日限额读 sys_config 的 ai.daily.limit（管理端可改），缺省 200；读库失败沿用上次值。
 */
@Component
public class AiRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(AiRateLimiter.class);

    private static final int PER_MINUTE = 20;
    private static final int DEFAULT_PER_DAY = 200;
    private static final String DAY_LIMIT_KEY = "ai.daily.limit";
    private static final long CONFIG_REFRESH_MS = 60_000L;

    private final StringRedisTemplate redis;
    private final LookupMapper lookupMapper;

    private volatile int perDay = DEFAULT_PER_DAY;
    private volatile long loadedAt = 0L;

    public AiRateLimiter(StringRedisTemplate redis, LookupMapper lookupMapper) {
        this.redis = redis;
        this.lookupMapper = lookupMapper;
    }

    public void check(Long userId) {
        if (userId == null) {
            return;
        }
        try {
            String minuteKey = "ai:rate:min:" + userId + ":" + LocalDateTime.now().getMinute()
                    + ":" + LocalDateTime.now().getHour() + ":" + LocalDate.now();
            long minuteCount = increment(minuteKey, Duration.ofMinutes(2));
            if (minuteCount > PER_MINUTE) {
                throw new BizException(ErrorCode.TOO_MANY_REQUESTS, "AI 助手请求过于频繁，请稍后再试");
            }

            String dayKey = "ai:rate:day:" + userId + ":" + LocalDate.now();
            long dayCount = increment(dayKey, Duration.ofHours(25));
            if (dayCount > perDay()) {
                throw new BizException(ErrorCode.TOO_MANY_REQUESTS, "今日 AI 使用次数已达上限，请明天再试");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("AI 限流检查失败，放行本次请求: {}", e.toString());
        }
    }

    private long increment(String key, Duration ttl) {
        // 第一次请求：SET NX 写入 1 并带过期时间，计数与过期一步完成
        Boolean first = redis.opsForValue().setIfAbsent(key, "1", ttl);
        if (Boolean.TRUE.equals(first)) {
            return 1L;
        }
        Long count = redis.opsForValue().increment(key);
        return count == null ? 0L : count;
    }

    private int perDay() {
        long now = System.currentTimeMillis();
        if (now - loadedAt > CONFIG_REFRESH_MS) {
            loadedAt = now;
            try {
                String value = lookupMapper.configValue(DAY_LIMIT_KEY);
                if (value != null) {
                    int parsed = Integer.parseInt(value.trim());
                    if (parsed > 0) {
                        perDay = parsed;
                    }
                }
            } catch (Exception e) {
                log.debug("读取 {} 失败，沿用 {}：{}", DAY_LIMIT_KEY, perDay, e.toString());
            }
        }
        return perDay;
    }
}

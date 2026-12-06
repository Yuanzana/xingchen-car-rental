package com.carrental.user.service;

import com.carrental.common.BizException;
import com.carrental.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 登录防爆破：同一用户名 / 同一 IP 在 15 分钟内连续失败 5 次即锁定，窗口过后自动解锁。
 * Redis 不可用时 fail-open（与 AI 限流口径一致），只记日志不影响登录。
 * 管理员账号可重置任意用户密码、发起退款，登录接口不能没有这层保护（R-10）。
 */
@Component
public class LoginRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final StringRedisTemplate redis;

    public LoginRateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** 登录前检查：已锁定直接拒绝，不再比对密码 */
    public void assertNotLocked(String username, String ip) {
        try {
            if (failures(userKey(username)) >= MAX_FAILURES) {
                throw new BizException(ErrorCode.TOO_MANY_REQUESTS,
                        "该账号登录失败次数过多，请 15 分钟后再试");
            }
            if (failures(ipKey(ip)) >= MAX_FAILURES * 4) {
                throw new BizException(ErrorCode.TOO_MANY_REQUESTS,
                        "该网络环境登录失败次数过多，请稍后再试");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("登录限流检查失败，放行本次请求: {}", e.toString());
        }
    }

    public void recordFailure(String username, String ip) {
        try {
            increment(userKey(username));
            increment(ipKey(ip));
        } catch (Exception e) {
            log.debug("登录失败计数失败: {}", e.toString());
        }
    }

    public void reset(String username, String ip) {
        try {
            redis.delete(userKey(username));
            redis.delete(ipKey(ip));
        } catch (Exception e) {
            log.debug("登录计数清理失败: {}", e.toString());
        }
    }

    private long increment(String key) {
        Boolean first = redis.opsForValue().setIfAbsent(key, "1", WINDOW);
        if (Boolean.TRUE.equals(first)) {
            return 1L;
        }
        Long count = redis.opsForValue().increment(key);
        return count == null ? 0L : count;
    }

    private long failures(String key) {
        String value = redis.opsForValue().get(key);
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private String userKey(String username) {
        return "login:fail:user:" + (username == null ? "" : username.trim().toLowerCase());
    }

    private String ipKey(String ip) {
        return "login:fail:ip:" + (ip == null ? "unknown" : ip);
    }
}

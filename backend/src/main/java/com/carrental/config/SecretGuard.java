package com.carrental.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * 启动前校验密钥：禁止使用仓库内置默认值 / 示例占位值，长度必须 >= 32 字节，两个密钥不得相同。
 * <p>
 * 触发条件（满足其一即视为生产，校验失败直接阻止启动）：
 * <ul>
 *   <li>Spring profile 包含 {@code prod}；</li>
 *   <li>环境变量 {@code APP_ENV=production}（compose 默认注入，避免只依赖 profile）。</li>
 * </ul>
 * 非生产环境不拦截，但仍在使用默认值时打一条 WARN，提醒开发者。
 */
@Component
public class SecretGuard {

    private static final Logger log = LoggerFactory.getLogger(SecretGuard.class);

    /** 仓库内置默认值与 .env.example 占位值：这些都视为"公开值" */
    private static final List<String> KNOWN_PUBLIC_VALUES = List.of(
            "car-rental-dev-secret-key-please-change-32bytes",
            "internal-service-secret-please-change-32b",
            "change-me-to-a-random-32-bytes-secret",
            "change-me-to-another-random-32-bytes"
    );
    private static final int MIN_BYTES = 32;

    private final Environment environment;
    private final String jwtSecret;
    private final String internalSecret;
    private final boolean production;

    public SecretGuard(Environment environment,
                       @Value("${app.jwt.secret}") String jwtSecret,
                       @Value("${app.internal.secret}") String internalSecret,
                       @Value("${app.env:${APP_ENV:dev}}") String appEnv) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.internalSecret = internalSecret;
        this.production = Arrays.asList(environment.getActiveProfiles()).contains("prod")
                || "production".equalsIgnoreCase(appEnv);
    }

    @PostConstruct
    public void validate() {
        boolean jwtDefault = isPublicValue(jwtSecret);
        boolean internalDefault = isPublicValue(internalSecret);
        if (!production) {
            if (jwtDefault) {
                log.warn("APP_JWT_SECRET 仍为仓库默认值，仅限本地开发；生产部署必须替换");
            }
            if (internalDefault) {
                log.warn("APP_INTERNAL_SECRET 仍为仓库默认值，仅限本地开发；生产部署必须替换");
            }
            return;
        }
        check("APP_JWT_SECRET", jwtSecret);
        check("APP_INTERNAL_SECRET", internalSecret);
        if (jwtSecret.equals(internalSecret)) {
            throw new IllegalStateException("APP_JWT_SECRET 与 APP_INTERNAL_SECRET 不得相同："
                    + "否则用户 token 与内部 token 可互相解析");
        }
    }

    private void check(String name, String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " 未配置，生产环境禁止启动");
        }
        if (isPublicValue(value) || value.contains("change-me") || value.contains("please-change")) {
            throw new IllegalStateException(name + " 仍在使用仓库默认值 / 示例占位值，生产环境禁止启动");
        }
        int bytes = value.getBytes(StandardCharsets.UTF_8).length;
        if (bytes < MIN_BYTES) {
            throw new IllegalStateException(name + " 长度不足 32 字节（当前 " + bytes + "）");
        }
    }

    private boolean isPublicValue(String value) {
        return value != null && KNOWN_PUBLIC_VALUES.contains(value);
    }
}

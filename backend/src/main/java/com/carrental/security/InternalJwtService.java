package com.carrental.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * 内部 JWT：Java 签发 → Python 校验，用于 AI 服务取数。
 * 约束（见 docs/01 §6.2）：HS256、aud=ai、exp=ttl（默认 300s，需覆盖整条 SSE 流）、sub=userId、jti=traceId。
 * <p>
 * 算法必须显式指定：{@code signWith(key)} 会按密钥长度自动升级（48 字节起 HS384、64 字节起 HS512），
 * 而 Python 侧固定只接受 HS256，密钥一长 Java → Python 的所有调用都会 401。
 */
@Component
public class InternalJwtService {

    private final SecretKey key;
    private final String audience;
    private final long ttlSeconds;

    public InternalJwtService(@Value("${app.internal.secret}") String secret,
                              @Value("${app.internal.audience:ai}") String audience,
                              @Value("${app.internal.ttl-seconds:300}") long ttlSeconds) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.audience = audience;
        this.ttlSeconds = ttlSeconds;
    }

    public String issue(Long userId, String traceId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .id(traceId)
                .audience().add(audience).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(ttlSeconds)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** 校验内部 token，返回 claims；非法直接抛 JwtException */
    public Claims verify(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireAudience(audience)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}

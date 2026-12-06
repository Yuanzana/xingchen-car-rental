package com.carrental.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void 签发后可解析出身份() {
        JwtService service = new JwtService(SECRET, 3600);
        String token = service.issue(7L, "tester", "CUSTOMER");
        LoginUser user = service.parse(token);
        assertEquals(7L, user.id());
        assertEquals("tester", user.username());
        assertEquals("CUSTOMER", user.role());
    }

    @Test
    void 过期令牌解析失败() {
        JwtService service = new JwtService(SECRET, -1);
        String token = service.issue(7L, "tester", "CUSTOMER");
        assertThrows(Exception.class, () -> service.parse(token));
    }

    @Test
    void 换密钥后签名校验失败() {
        String token = new JwtService(SECRET, 3600).issue(7L, "tester", "CUSTOMER");
        JwtService other = new JwtService("ffffffffffffffffffffffffffffffff", 3600);
        assertThrows(Exception.class, () -> other.parse(token));
    }

    @Test
    void 内部令牌带审计与受众() {
        InternalJwtService internal = new InternalJwtService(SECRET, "ai", 60);
        String token = internal.issue(9L, "t_abc123");
        var claims = internal.verify(token);
        assertEquals("9", claims.getSubject());
        assertEquals("t_abc123", claims.getId());
        assertEquals(java.util.List.of("ai"), claims.getAudience().stream().toList());
    }

    @Test
    void 密钥较长时签名算法仍是_HS256() {
        // Python 侧固定按 HS256 校验；signWith(key) 在密钥达到 64 字节时会自动升级为 HS512，
        // 导致 Java → Python 的全部内部调用 401，所以密钥再长也必须签 HS256
        String longSecret = "0123456789abcdef".repeat(4);
        javax.crypto.SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                longSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var parser = io.jsonwebtoken.Jwts.parser().verifyWith(key);

        String internal = new InternalJwtService(longSecret, "ai", 60).issue(9L, "t_long");
        assertEquals("HS256", parser.build().parseSignedClaims(internal).getHeader().getAlgorithm());

        String user = new JwtService(longSecret, 3600).issue(7L, "tester", "CUSTOMER");
        assertEquals("HS256", parser.build().parseSignedClaims(user).getHeader().getAlgorithm());
    }
}

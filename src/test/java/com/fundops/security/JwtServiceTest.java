package com.fundops.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// JWT 签发与校验单元测试
class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-must-be-at-least-32-bytes-long";

    private final JwtService jwtService = new JwtService(SECRET, 24);

    @Test
    @DisplayName("签发的 token 能解析出用户名和角色")
    void generateAndParse() {
        String token = jwtService.generateToken("zhangsan", "ADMIN");

        assertEquals("zhangsan", jwtService.extractUsername(token));
        assertEquals("ADMIN", jwtService.extractRole(token));
        assertEquals(JwtService.TokenStatus.VALID, jwtService.resolveToken(token));
    }

    @Test
    @DisplayName("过期 token 返回 EXPIRED")
    void expiredToken() {
        // 过期时间为负数，签发即过期
        JwtService expiredService = new JwtService(SECRET, -1);
        String token = expiredService.generateToken("zhangsan", "USER");

        assertEquals(JwtService.TokenStatus.EXPIRED, jwtService.resolveToken(token));
    }

    @Test
    @DisplayName("伪造/格式错误的 token 返回 INVALID")
    void invalidToken() {
        assertEquals(JwtService.TokenStatus.INVALID, jwtService.resolveToken("not-a-jwt"));

        // 用另一把密钥签发的 token，验签失败
        JwtService otherKeyService = new JwtService("another-secret-key-must-be-at-least-32-bytes", 24);
        String foreignToken = otherKeyService.generateToken("zhangsan", "USER");

        assertEquals(JwtService.TokenStatus.INVALID, jwtService.resolveToken(foreignToken));
    }

    @Test
    @DisplayName("解析非法 token 抛出异常而不是返回数据")
    void extractFromInvalidTokenThrows() {
        assertThrows(Exception.class, () -> jwtService.extractUsername("not-a-jwt"));
    }

    @Test
    @DisplayName("签发的 token 是标准 JWT 三段式结构")
    void tokenHasThreeSegments() {
        String token = jwtService.generateToken("zhangsan", "USER");

        // header.payload.signature
        assertEquals(3, token.split("\\.").length);
        assertNotEquals("", token);
    }
}

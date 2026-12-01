package com.fundops.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

// JWT 签发与解析
@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(
            @Value("${fundops.jwt.secret}") String secret,
            @Value("${fundops.jwt.expiration-hours:24}") long expirationHours) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationHours * 3600_000L;
    }

    // Token 验证结果
    public enum TokenStatus {
        VALID,      // 有效
        EXPIRED,    // 已过期
        INVALID     // 签名错误/格式错误
    }

    // 签发 token
    public String generateToken(String username, String role) {
        Date now = new Date();
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
    }

    // 从 token 解析用户名
    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    // 从 token 解析角色
    public String extractRole(String token) {
        return parseClaims(token).get("role", String.class);
    }

    // 解析 token，返回验证状态（明确区分过期 vs 无效）
    public TokenStatus resolveToken(String token) {
        try {
            Claims claims = parseClaims(token);
            // 签名 + 格式 OK，再检查过期
            if (claims.getExpiration().before(new Date())) {
                return TokenStatus.EXPIRED;
            }
            return TokenStatus.VALID;
        } catch (ExpiredJwtException e) {
            // jjwt 0.12.x 在 parseSignedClaims 时如果过期会抛这个
            return TokenStatus.EXPIRED;
        } catch (SignatureException | MalformedJwtException | IllegalArgumentException e) {
            return TokenStatus.INVALID;
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}

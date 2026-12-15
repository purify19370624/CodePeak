package com.codeleap.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 短期访问令牌：携带用户 id、密码指纹和可撤销会话 ID。
 * 角色和账号状态每次请求都从库里读，所以改权限、禁用账号立即生效；改密码后指纹变化，旧 token 全部失效。
 */
@Service
public class JwtService {

    private final SecretKey key;
    private final Duration expire;

    public JwtService(@Value("${jwt.secret}") String secret, @Value("${jwt.expire}") Duration expire) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expire = expire;
    }

    public String issue(Long userId, String passwordHash, String sessionId) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(String.valueOf(userId))
            .claim("pv", passwordHash.hashCode())
            .claim("sid", sessionId)
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(expire)))
            .signWith(key)
            .compact();
    }

    /** 签名或过期不对就抛 {@link io.jsonwebtoken.JwtException}，调用方按未登录处理。 */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}

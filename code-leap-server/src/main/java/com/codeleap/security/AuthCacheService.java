package com.codeleap.security;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/** Redis 中的短期鉴权上下文；数据库仍是会话和用户状态的最终来源。 */
@Service
public class AuthCacheService {

    private static final Logger log = LoggerFactory.getLogger(AuthCacheService.class);
    private static final String KEY_PREFIX = "codeleap:auth:context:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final Duration maxTtl;
    private final AtomicBoolean warnedAboutRedis = new AtomicBoolean(false);
    private final AtomicLong redisRetryAfter = new AtomicLong();

    public AuthCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                            @Value("${auth.cache.redis-enabled:true}") boolean redisEnabled,
                            @Value("${auth.cache.ttl:10m}") Duration maxTtl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.maxTtl = maxTtl.isNegative() ? Duration.ZERO : maxTtl;
    }

    public AuthContext get(String sessionId) {
        if (!redisReady() || sessionId == null) {
            return null;
        }
        try {
            String value = redisTemplate.opsForValue().get(key(sessionId));
            if (value == null) {
                return null;
            }
            AuthContext context = objectMapper.readValue(value, AuthContext.class);
            return context.expiresAtEpochMillis() > System.currentTimeMillis() ? context : null;
        } catch (DataAccessException e) {
            redisUnavailable(e);
            return null;
        } catch (Exception e) {
            log.warn("忽略无法解析的鉴权缓存：{}", sessionId);
            evict(sessionId);
            return null;
        }
    }

    public void put(String sessionId, AuthContext context, LocalDateTime sessionExpiresAt) {
        if (!redisReady()) {
            return;
        }
        Duration remaining = Duration.between(LocalDateTime.now(), sessionExpiresAt);
        Duration ttl = remaining.compareTo(maxTtl) > 0 ? maxTtl : remaining;
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key(sessionId), objectMapper.writeValueAsString(context), ttl);
        } catch (DataAccessException e) {
            redisUnavailable(e);
        } catch (Exception e) {
            log.warn("写入鉴权缓存失败：{}", sessionId);
        }
    }

    public void evict(String sessionId) {
        if (!redisReady() || sessionId == null) {
            return;
        }
        try {
            redisTemplate.delete(key(sessionId));
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public void evictAll(Collection<String> sessionIds) {
        if (!redisReady() || sessionIds == null || sessionIds.isEmpty()) {
            return;
        }
        deleteSessions(sessionIds);
    }

    /** One-shot cleanup for permanently deleted users, including while the circuit is open. */
    public void purgeAll(Collection<String> sessionIds) {
        if (!redisEnabled || redisTemplate == null || sessionIds == null || sessionIds.isEmpty()) {
            return;
        }
        deleteSessions(sessionIds);
    }

    private void deleteSessions(Collection<String> sessionIds) {
        try {
            redisTemplate.delete(sessionIds.stream().map(AuthCacheService::key).toList());
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public static AuthContext context(Long userId, String passwordHash, boolean enabled,
                                      List<String> roles, LocalDateTime expiresAt) {
        long expiresAtMillis = expiresAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return new AuthContext(userId, passwordHash.hashCode(), enabled, List.copyOf(roles), expiresAtMillis);
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= redisRetryAfter.get();
    }

    private void redisUnavailable(DataAccessException e) {
        redisRetryAfter.set(System.currentTimeMillis() + 60_000);
        if (warnedAboutRedis.compareAndSet(false, true)) {
            log.warn("Redis 鉴权缓存不可用，临时回退数据库校验：{}", e.getMessage());
        }
    }

    private static String key(String sessionId) {
        return KEY_PREFIX + sessionId;
    }

    public record AuthContext(
        Long userId,
        int passwordFingerprint,
        boolean enabled,
        List<String> roles,
        long expiresAtEpochMillis
    ) {
    }
}

package com.codeleap.recommendation;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/** Redis 保存完整的推荐响应，页面命中时不再访问学情表或执行评分。 */
@Service
public class RecommendationCacheService {
    private static final Logger log = LoggerFactory.getLogger(RecommendationCacheService.class);
    private static final String PREFIX = "codeleap:recommendation:user:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final Duration ttl;
    private final AtomicLong retryAfter = new AtomicLong();
    private final AtomicBoolean warned = new AtomicBoolean(false);

    public RecommendationCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                      @Value("${recommendation.refresh.redis-enabled:true}") boolean redisEnabled,
                                      @Value("${recommendation.refresh.cache-ttl:24h}") Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.ttl = ttl == null || ttl.isNegative() ? Duration.ZERO : ttl;
    }

    public RecommendationResultVO get(long userId) {
        if (!ready() || ttl.isZero()) return null;
        String key = key(userId);
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) return null;
            return objectMapper.readValue(value, RecommendationResultVO.class);
        } catch (DataAccessException error) {
            unavailable(error);
            return null;
        } catch (Exception error) {
            try {
                redisTemplate.delete(key);
            } catch (DataAccessException ignored) {
                // 损坏的缓存不阻断读取，下面会回退到 MySQL 快照。
            }
            return null;
        }
    }

    /** 返回 false 时调度任务不能确认队列，下一轮会重试写 Redis；MySQL 快照仍可兜底读取。 */
    public boolean put(long userId, RecommendationResultVO value) {
        if (!redisEnabled) return true;
        if (!ready() || ttl.isZero()) return false;
        try {
            redisTemplate.opsForValue().set(key(userId), objectMapper.writeValueAsString(value), ttl);
            return true;
        } catch (DataAccessException error) {
            unavailable(error);
            return false;
        } catch (Exception error) {
            log.warn("Unable to serialize personalized recommendation for user {}", userId);
            return false;
        }
    }

    public void purgeUser(long userId) {
        if (!redisEnabled || redisTemplate == null) return;
        try {
            redisTemplate.delete(key(userId));
        } catch (DataAccessException error) {
            unavailable(error);
        }
    }

    private boolean ready() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= retryAfter.get();
    }

    private void unavailable(DataAccessException error) {
        retryAfter.set(System.currentTimeMillis() + 30_000);
        if (warned.compareAndSet(false, true)) {
            log.warn("Recommendation Redis cache unavailable, falling back to MySQL: {}", error.getMessage());
        }
    }

    static String key(long userId) {
        return PREFIX + userId;
    }
}

package com.codeleap.judge;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.codeleap.common.RedisKeyCleanup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/** Completed submissions are immutable, so their complete result can be cached safely. */
@Service
public class JudgeResultCacheService {

    private static final Logger log = LoggerFactory.getLogger(JudgeResultCacheService.class);
    private static final String PREFIX = "codeleap:judge:result:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final Duration ttl;
    private final AtomicBoolean warned = new AtomicBoolean(false);
    private final AtomicLong retryAfter = new AtomicLong();

    public JudgeResultCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                   @Value("${judge.result-cache.redis-enabled:true}") boolean redisEnabled,
                                   @Value("${judge.result-cache.ttl:30m}") Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.ttl = ttl.isNegative() ? Duration.ZERO : ttl;
    }

    public JudgeVO get(Long userId, Long submissionId) {
        if (!redisReady() || userId == null || submissionId == null || ttl.isZero()) {
            return null;
        }
        String key = key(userId, submissionId);
        try {
            String value = redisTemplate.opsForValue().get(key);
            if (value == null) {
                return null;
            }
            JudgeVO result = objectMapper.readValue(value, JudgeVO.class);
            if (!submissionId.equals(result.id()) || !terminal(result.status())) {
                redisTemplate.delete(key);
                return null;
            }
            return result;
        } catch (DataAccessException e) {
            redisUnavailable(e);
            return null;
        } catch (Exception e) {
            try {
                redisTemplate.delete(key);
            } catch (DataAccessException ignored) {
                // A malformed cache entry is ignored; the database remains authoritative.
            }
            return null;
        }
    }

    public void purgeUser(Long userId) {
        if (!redisEnabled || userId == null) {
            return;
        }
        RedisKeyCleanup.deleteByPattern(redisTemplate, PREFIX + userId + ":*");
    }

    public void put(Long userId, JudgeVO result) {
        if (!redisReady() || userId == null || result == null || result.id() == null
            || !terminal(result.status()) || ttl.isZero()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key(userId, result.id()), objectMapper.writeValueAsString(result), ttl);
        } catch (DataAccessException e) {
            redisUnavailable(e);
        } catch (Exception e) {
            log.debug("Unable to serialize completed judge result {}", result.id());
        }
    }

    public static boolean terminal(String status) {
        return status != null && !JudgeStatus.PENDING.name().equals(status)
            && !JudgeStatus.JUDGING.name().equals(status);
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= retryAfter.get();
    }

    private void redisUnavailable(DataAccessException e) {
        retryAfter.set(System.currentTimeMillis() + 30_000);
        if (warned.compareAndSet(false, true)) {
            log.warn("Redis judge result cache unavailable, using the database: {}", e.getMessage());
        }
    }

    private static String key(Long userId, Long submissionId) {
        return PREFIX + userId + ":" + submissionId;
    }
}

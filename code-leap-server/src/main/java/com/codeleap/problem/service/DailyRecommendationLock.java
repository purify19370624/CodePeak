package com.codeleap.problem.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class DailyRecommendationLock {

    private static final Logger log = LoggerFactory.getLogger(DailyRecommendationLock.class);
    private static final DateTimeFormatter KEY_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>("""
        if redis.call('GET', KEYS[1]) == ARGV[1] then
          return redis.call('DEL', KEYS[1])
        end
        return 0
        """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final boolean redisEnabled;
    private final Duration ttl;

    public DailyRecommendationLock(
            StringRedisTemplate redisTemplate,
            @Value("${problem.daily-recommend.redis-enabled:true}") boolean redisEnabled,
            @Value("${problem.daily-recommend.lock-ttl:5m}") Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.redisEnabled = redisEnabled;
        this.ttl = ttl;
    }

    /** SET key token NX EX ttl; returns null when another instance owns today's task. */
    public String tryAcquire(LocalDate date) {
        if (!redisEnabled) {
            return null;
        }
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey(date), token, ttl);
            return Boolean.TRUE.equals(acquired) ? token : null;
        } catch (DataAccessException error) {
            log.warn("Unable to acquire daily recommendation lock: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            return null;
        }
    }

    public void release(LocalDate date, String token) {
        if (!redisEnabled || token == null) {
            return;
        }
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(lockKey(date)), token);
        } catch (DataAccessException error) {
            log.warn("Unable to release daily recommendation lock: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        }
    }

    String lockKey(LocalDate date) {
        return "codeleap:daily-recommend:" + KEY_DATE.format(date) + ":lock";
    }
}

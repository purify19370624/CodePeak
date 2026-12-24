package com.codeleap.judge;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.codeleap.common.BizException;
import com.codeleap.common.RedisKeyCleanup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

/** 按用户限制每分钟提交次数；Redis 不可用时退回单实例计数，避免限流故障放大成提交故障。 */
@Component
public class JudgeRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(JudgeRateLimiter.class);
    private static final RedisScript<Long> FIXED_WINDOW_SCRIPT = new DefaultRedisScript<>(
        "local count = redis.call('INCR', KEYS[1]) "
            + "if count == 1 then redis.call('EXPIRE', KEYS[1], 70) end "
            + "if count > tonumber(ARGV[1]) then return 0 else return 1 end",
        Long.class);

    private final StringRedisTemplate redisTemplate;
    private final boolean redisEnabled;
    private final int limitPerMinute;
    private final ConcurrentHashMap<Long, LocalWindow> localWindows = new ConcurrentHashMap<>();
    private final AtomicBoolean warnedAboutRedis = new AtomicBoolean(false);
    private final AtomicLong redisRetryAfter = new AtomicLong();

    public JudgeRateLimiter(StringRedisTemplate redisTemplate,
                            @Value("${judge.max-submissions-per-minute:10}") int limitPerMinute,
                            @Value("${judge.rate-limit-redis-enabled:true}") boolean redisEnabled) {
        this.redisTemplate = redisTemplate;
        this.limitPerMinute = Math.max(1, limitPerMinute);
        this.redisEnabled = redisEnabled;
    }

    public void checkAndConsume(Long userId) {
        long minute = Instant.now().getEpochSecond() / 60;
        if (redisEnabled && redisTemplate != null && System.currentTimeMillis() >= redisRetryAfter.get()) {
            try {
                String key = "codeleap:judge:rate:" + userId + ":" + minute;
                Long allowed = redisTemplate.execute(FIXED_WINDOW_SCRIPT, List.of(key),
                    String.valueOf(limitPerMinute));
                if (allowed == null || allowed == 0L) {
                    throw tooManyRequests();
                }
                return;
            } catch (DataAccessException e) {
                redisRetryAfter.set(System.currentTimeMillis() + 60_000);
                if (warnedAboutRedis.compareAndSet(false, true)) {
                    log.warn("Redis 限流不可用，临时退回单实例内存限流：{}", e.getMessage());
                }
            }
        }
        if (!consumeLocally(userId, minute)) {
            throw tooManyRequests();
        }
    }

    public void purgeUser(Long userId) {
        if (userId == null) {
            return;
        }
        localWindows.remove(userId);
        if (redisEnabled && redisTemplate != null) {
            RedisKeyCleanup.deleteByPattern(redisTemplate, "codeleap:judge:rate:" + userId + ":*");
        }
    }

    private boolean consumeLocally(Long userId, long minute) {
        AtomicBoolean allowed = new AtomicBoolean(true);
        localWindows.compute(userId, (id, current) -> {
            int count = current == null || current.minute() != minute ? 1 : current.count() + 1;
            if (count > limitPerMinute) {
                allowed.set(false);
            }
            return new LocalWindow(minute, count);
        });
        if (localWindows.size() > 10_000) {
            localWindows.entrySet().removeIf(entry -> entry.getValue().minute() < minute - 1);
        }
        return allowed.get();
    }

    private static BizException tooManyRequests() {
        return new BizException(HttpStatus.TOO_MANY_REQUESTS, "提交过于频繁，请稍后再试");
    }

    private record LocalWindow(long minute, int count) {
    }
}

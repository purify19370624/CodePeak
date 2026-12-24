package com.codeleap.user.service;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.codeleap.common.BizException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** 记录失败登录次数，分别限制同一账号和同一来源地址；成功登录会清除对应失败计数。 */
@Component
public class LoginRateLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);
    private static final RedisScript<Long> ALLOW_SCRIPT = new DefaultRedisScript<>(
        "local userCount = tonumber(redis.call('GET', KEYS[1]) or '0') "
            + "local ipCount = tonumber(redis.call('GET', KEYS[2]) or '0') "
            + "if userCount >= tonumber(ARGV[1]) or ipCount >= tonumber(ARGV[2]) then return 0 end "
            + "return 1", Long.class);
    private static final RedisScript<Long> FAILURE_SCRIPT = new DefaultRedisScript<>(
        "local userCount = redis.call('INCR', KEYS[1]) "
            + "if userCount == 1 then redis.call('EXPIRE', KEYS[1], ARGV[3]) end "
            + "local ipCount = redis.call('INCR', KEYS[2]) "
            + "if ipCount == 1 then redis.call('EXPIRE', KEYS[2], ARGV[3]) end "
            + "return 1", Long.class);

    private final StringRedisTemplate redisTemplate;
    private final boolean redisEnabled;
    private final int maxFailedPerUser;
    private final int maxFailedPerIp;
    private final long windowSeconds;
    private final ConcurrentHashMap<String, FailureWindow> localWindows = new ConcurrentHashMap<>();
    private final AtomicBoolean warnedAboutRedis = new AtomicBoolean(false);
    private final AtomicLong redisRetryAfter = new AtomicLong();

    public LoginRateLimiter(StringRedisTemplate redisTemplate,
                            @Value("${auth.login.rate-limit-redis-enabled:true}") boolean redisEnabled,
                            @Value("${auth.login.max-failed-per-user:5}") int maxFailedPerUser,
                            @Value("${auth.login.max-failed-per-ip:30}") int maxFailedPerIp,
                            @Value("${auth.login.window-seconds:900}") long windowSeconds) {
        this.redisTemplate = redisTemplate;
        this.redisEnabled = redisEnabled;
        this.maxFailedPerUser = Math.max(1, maxFailedPerUser);
        this.maxFailedPerIp = Math.max(1, maxFailedPerIp);
        this.windowSeconds = Math.max(60, windowSeconds);
    }

    public void assertAllowed(String username, String clientIp) {
        String userKey = userKey(username);
        String ipKey = ipKey(clientIp);
        if (redisReady()) {
            try {
                Long allowed = redisTemplate.execute(ALLOW_SCRIPT, List.of(userKey, ipKey),
                    String.valueOf(maxFailedPerUser), String.valueOf(maxFailedPerIp));
                if (allowed != null && allowed == 0L) {
                    throw tooManyAttempts();
                }
                if (allowed != null) {
                    return;
                }
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        if (localCount(userKey) >= maxFailedPerUser || localCount(ipKey) >= maxFailedPerIp) {
            throw tooManyAttempts();
        }
    }

    public void recordFailure(String username, String clientIp) {
        String userKey = userKey(username);
        String ipKey = ipKey(clientIp);
        if (redisReady()) {
            try {
                redisTemplate.execute(FAILURE_SCRIPT, List.of(userKey, ipKey),
                    String.valueOf(maxFailedPerUser), String.valueOf(maxFailedPerIp),
                    String.valueOf(windowSeconds));
                return;
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        incrementLocal(userKey);
        incrementLocal(ipKey);
    }

    public void reset(String username, String clientIp) {
        String userKey = userKey(username);
        String ipKey = ipKey(clientIp);
        localWindows.remove(userKey);
        localWindows.remove(ipKey);
        if (redisReady()) {
            try {
                redisTemplate.delete(List.of(userKey, ipKey));
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
    }

    /** Removes account-scoped counters without touching counters shared by other users on an IP. */
    public void purgeUser(String username, String email) {
        List<String> keys = new java.util.ArrayList<>(2);
        if (username != null && !username.isBlank()) {
            keys.add(userKey(username));
        }
        if (email != null && !email.isBlank()) {
            String emailKey = userKey(email);
            if (!keys.contains(emailKey)) {
                keys.add(emailKey);
            }
        }
        if (keys.isEmpty()) {
            return;
        }
        localWindows.keySet().removeAll(keys);
        if (redisEnabled && redisTemplate != null) {
            try {
                redisTemplate.delete(keys);
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
    }

    private int localCount(String key) {
        long now = System.currentTimeMillis();
        FailureWindow window = localWindows.get(key);
        if (window == null || window.expiresAt() <= now) {
            localWindows.remove(key, window);
            return 0;
        }
        return window.count();
    }

    private void incrementLocal(String key) {
        long now = System.currentTimeMillis();
        localWindows.compute(key, (ignored, current) -> {
            if (current == null || current.expiresAt() <= now) {
                return new FailureWindow(now + windowSeconds * 1000, 1);
            }
            return new FailureWindow(current.expiresAt(), current.count() + 1);
        });
        if (localWindows.size() > 10_000) {
            localWindows.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        }
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= redisRetryAfter.get();
    }

    private void redisUnavailable(DataAccessException e) {
        redisRetryAfter.set(System.currentTimeMillis() + 60_000);
        if (warnedAboutRedis.compareAndSet(false, true)) {
            log.warn("Redis 登录限流不可用，临时退回单实例计数：{}", e.getMessage());
        }
    }

    private static String userKey(String username) {
        return "codeleap:login:user:" + username.trim().toLowerCase(Locale.ROOT);
    }

    private static String ipKey(String clientIp) {
        return "codeleap:login:ip:" + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp);
    }

    private static BizException tooManyAttempts() {
        return new BizException(HttpStatus.TOO_MANY_REQUESTS, "登录尝试过多，请稍后再试");
    }

    private record FailureWindow(long expiresAt, int count) {
    }
}

package com.codeleap.judge;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/** Local waiters are notified directly and other API instances receive the same event over Redis. */
@Service
public class JudgeCompletionEventService implements MessageListener {

    public static final String CHANNEL = "codeleap:judge:completed";
    private static final Logger log = LoggerFactory.getLogger(JudgeCompletionEventService.class);

    private final StringRedisTemplate redisTemplate;
    private final boolean redisEnabled;
    private final Map<String, Set<CompletableFuture<Void>>> waiters = new ConcurrentHashMap<>();
    private final AtomicLong lastWarningAt = new AtomicLong();

    public JudgeCompletionEventService(StringRedisTemplate redisTemplate,
                                       @Value("${judge.events.redis-enabled:true}") boolean redisEnabled) {
        this.redisTemplate = redisTemplate;
        this.redisEnabled = redisEnabled;
    }

    public CompletableFuture<Void> register(Long userId, Long submissionId) {
        CompletableFuture<Void> waiter = new CompletableFuture<>();
        String key = key(userId, submissionId);
        waiters.compute(key, (ignored, current) -> {
            Set<CompletableFuture<Void>> values = current == null
                ? ConcurrentHashMap.newKeySet() : current;
            values.add(waiter);
            return values;
        });
        waiter.whenComplete((ignored, error) -> waiters.computeIfPresent(key, (k, values) -> {
            values.remove(waiter);
            return values.isEmpty() ? null : values;
        }));
        return waiter;
    }

    public void publish(Long userId, Long submissionId) {
        if (userId == null || submissionId == null) {
            return;
        }
        notifyLocal(key(userId, submissionId));
        if (!redisEnabled || redisTemplate == null) {
            return;
        }
        try {
            redisTemplate.convertAndSend(CHANNEL, userId + ":" + submissionId);
        } catch (DataAccessException e) {
            long now = System.currentTimeMillis();
            long previous = lastWarningAt.get();
            if (now - previous > 60_000 && lastWarningAt.compareAndSet(previous, now)) {
                log.warn("Redis judge completion events unavailable for cross-instance waiters: {}",
                    e.getMessage());
            }
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String key = new String(message.getBody(), StandardCharsets.UTF_8);
        if (key.indexOf(':') > 0) {
            notifyLocal(key);
        }
    }

    private void notifyLocal(String key) {
        Set<CompletableFuture<Void>> values = waiters.remove(key);
        if (values == null) {
            return;
        }
        for (CompletableFuture<Void> waiter : values) {
            waiter.complete(null);
        }
    }

    private static String key(Long userId, Long submissionId) {
        return userId + ":" + submissionId;
    }
}

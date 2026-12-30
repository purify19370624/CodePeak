package com.codeleap.common;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Deletes Redis keys by pattern without blocking Redis with the KEYS command. */
public final class RedisKeyCleanup {

    private static final Logger log = LoggerFactory.getLogger(RedisKeyCleanup.class);
    private static final int BATCH_SIZE = 500;

    private RedisKeyCleanup() {
    }

    public static void deleteByPattern(StringRedisTemplate redisTemplate, String pattern) {
        if (redisTemplate == null || pattern == null || pattern.isBlank()) {
            return;
        }
        try (Cursor<String> cursor = redisTemplate.scan(ScanOptions.scanOptions()
                .match(pattern)
                .count(BATCH_SIZE)
                .build())) {
            List<String> batch = new ArrayList<>(BATCH_SIZE);
            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= BATCH_SIZE) {
                    redisTemplate.delete(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                redisTemplate.delete(batch);
            }
        } catch (DataAccessException e) {
            log.warn("Unable to delete Redis keys matching {}: {}", pattern, e.getMessage());
        }
    }
}

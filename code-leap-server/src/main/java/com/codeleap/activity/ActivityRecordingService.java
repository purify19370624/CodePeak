package com.codeleap.activity;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import com.codeleap.common.RedisKeyCleanup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ActivityRecordingService {

    public static final String STREAM_KEY_DEFAULT = "codeleap:activity:archive:events";

    private static final Logger log = LoggerFactory.getLogger(ActivityRecordingService.class);
    private static final DefaultRedisScript<Long> HASH_SCRIPT = new DefaultRedisScript<>("""
        local value = redis.call('HINCRBY', KEYS[1], ARGV[1], ARGV[2])
        redis.call('EXPIREAT', KEYS[1], ARGV[3])
        if ARGV[9] == '1' then
          redis.call('XADD', KEYS[2], 'MAXLEN', '~', ARGV[4], '*',
            'eventId', ARGV[5], 'userId', ARGV[6], 'activityDate', ARGV[7],
            'delta', ARGV[8], 'occurredAt', ARGV[10])
        end
        return value
        """, Long.class);
    private static final DefaultRedisScript<Long> BITMAP_SCRIPT = new DefaultRedisScript<>("""
        local value = redis.call('SETBIT', KEYS[1], ARGV[1], 1)
        redis.call('EXPIREAT', KEYS[1], ARGV[2])
        if ARGV[8] == '1' then
          redis.call('XADD', KEYS[2], 'MAXLEN', '~', ARGV[3], '*',
            'eventId', ARGV[4], 'userId', ARGV[5], 'activityDate', ARGV[6],
            'delta', '1', 'occurredAt', ARGV[9])
        end
        return value
        """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;
    private final boolean redisEnabled;
    private final boolean archiveEnabled;
    private final boolean bitmapMode;
    private final int retentionMonths;
    private final String streamKey;
    private final int streamMaxLength;
    private final AtomicLong lastWarningAt = new AtomicLong();

    public ActivityRecordingService(
            StringRedisTemplate redisTemplate,
            Clock clock,
            @Value("${activity.redis-enabled:true}") boolean redisEnabled,
            @Value("${activity.archive.enabled:true}") boolean archiveEnabled,
            @Value("${activity.mode:hash}") String mode,
            @Value("${activity.retention-months:24}") int retentionMonths,
            @Value("${activity.archive.stream-key:" + STREAM_KEY_DEFAULT + "}") String streamKey,
            @Value("${activity.archive.max-stream-length:200000}") int streamMaxLength) {
        this.redisTemplate = redisTemplate;
        this.clock = clock;
        this.redisEnabled = redisEnabled;
        this.archiveEnabled = archiveEnabled;
        this.bitmapMode = "bitmap".equalsIgnoreCase(mode == null ? "" : mode.trim());
        this.retentionMonths = Math.max(2, retentionMonths);
        this.streamKey = streamKey;
        this.streamMaxLength = Math.max(1000, streamMaxLength);
    }

    /**
     * Called from the submission transaction. Redis and the stream are only touched after commit,
     * so a rolled-back submission never appears in the calendar or archive queue.
     */
    public void recordSubmission(long userId, long submissionId, Instant occurredAt) {
        if (!redisEnabled) {
            return;
        }
        Runnable task = () -> recordAfterCommit(userId, submissionId, occurredAt);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }

    /** Removes every monthly calendar cache owned by the user. */
    public void purgeUserCache(long userId) {
        if (!redisEnabled) {
            return;
        }
        RedisKeyCleanup.deleteByPattern(redisTemplate, "codeleap:activity:hash:" + userId + ":*");
        RedisKeyCleanup.deleteByPattern(redisTemplate, "codeleap:activity:bitmap:" + userId + ":*");
    }

    private void recordAfterCommit(long userId, long submissionId, Instant occurredAt) {
        ZonedDateTime localTime = occurredAt.atZone(clock.getZone());
        LocalDate activityDate = localTime.toLocalDate();
        YearMonth month = YearMonth.from(activityDate);
        long expiresAt = month.atDay(1).atStartOfDay(clock.getZone())
            .plusMonths(retentionMonths).toEpochSecond();
        String key = activityKey(bitmapMode, userId, month);
        String eventId = "submission:" + submissionId;
        try {
            if (bitmapMode) {
                redisTemplate.execute(BITMAP_SCRIPT, List.of(key, streamKey),
                    String.valueOf(activityDate.getDayOfMonth() - 1), String.valueOf(expiresAt),
                    String.valueOf(streamMaxLength), eventId, String.valueOf(userId),
                    activityDate.toString(), archiveEnabled ? "1" : "0", occurredAt.toString());
            } else {
                redisTemplate.execute(HASH_SCRIPT, List.of(key, streamKey),
                    String.valueOf(activityDate.getDayOfMonth()), "1", String.valueOf(expiresAt),
                    String.valueOf(streamMaxLength), eventId, String.valueOf(userId),
                    activityDate.toString(), archiveEnabled ? "1" : "0", occurredAt.toString());
            }
        } catch (RuntimeException error) {
            warnRedisUnavailable(error);
        }
    }

    static String activityKey(boolean bitmapMode, long userId, YearMonth month) {
        String storage = bitmapMode ? "bitmap" : "hash";
        return "codeleap:activity:" + storage + ":" + userId + ":" + month.toString().replace("-", "");
    }

    private void warnRedisUnavailable(RuntimeException error) {
        long now = clock.millis();
        long previous = lastWarningAt.get();
        if (now - previous > 60_000 && lastWarningAt.compareAndSet(previous, now)) {
            log.warn("Activity statistics could not be written to Redis: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        }
    }
}

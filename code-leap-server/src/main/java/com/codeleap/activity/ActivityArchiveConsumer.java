package com.codeleap.activity;

import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Range;
import org.springframework.data.redis.connection.RedisStreamCommands.XClaimOptions;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class ActivityArchiveConsumer {

    private static final Logger log = LoggerFactory.getLogger(ActivityArchiveConsumer.class);

    private final StringRedisTemplate redisTemplate;
    private final ActivityArchiveService archiveService;
    private final boolean enabled;
    private final String streamKey;
    private final String group;
    private final String consumerName;
    private final int batchSize;
    private final Duration claimIdle;
    private final AtomicLong lastRedisWarningAt = new AtomicLong();
    private volatile boolean groupReady;

    public ActivityArchiveConsumer(
            StringRedisTemplate redisTemplate,
            ActivityArchiveService archiveService,
            @Value("${activity.redis-enabled:true}") boolean redisEnabled,
            @Value("${activity.archive.enabled:true}") boolean archiveEnabled,
            @Value("${activity.archive.stream-key:" + ActivityRecordingService.STREAM_KEY_DEFAULT + "}") String streamKey,
            @Value("${activity.archive.group:codeleap-archive}") String group,
            @Value("${activity.archive.consumer-name:}") String configuredConsumerName,
            @Value("${activity.archive.batch-size:200}") int batchSize,
            @Value("${activity.archive.claim-idle-ms:120000}") long claimIdleMs) {
        this.redisTemplate = redisTemplate;
        this.archiveService = archiveService;
        this.enabled = redisEnabled && archiveEnabled;
        this.streamKey = streamKey;
        this.group = group;
        this.consumerName = configuredConsumerName == null || configuredConsumerName.isBlank()
            ? defaultConsumerName() : configuredConsumerName.trim();
        this.batchSize = Math.max(1, batchSize);
        this.claimIdle = Duration.ofMillis(Math.max(10_000L, claimIdleMs));
    }

    @Scheduled(fixedDelayString = "${activity.archive.poll-interval-ms:500}")
    public void consume() {
        if (!enabled) {
            return;
        }
        try {
            ensureGroup();
            List<MapRecord<String, Object, Object>> records = new ArrayList<>(batchSize);
            StreamOperations<String, Object, Object> streams = redisTemplate.opsForStream();
            records.addAll(readPending(streams, batchSize));
            if (records.size() < batchSize) {
                records.addAll(readNew(streams, batchSize - records.size()));
            }
            if (records.size() < batchSize) {
                records.addAll(claimStale(streams, batchSize - records.size()));
            }
            if (!records.isEmpty()) {
                archiveBatch(streams, records);
            }
        } catch (DataAccessException error) {
            warnRedisUnavailable(error);
            groupReady = false;
        } catch (RuntimeException error) {
            // Do not acknowledge the batch: the same consumer (or another consumer after the idle
            // timeout) will retry it. The archive event log makes that retry idempotent.
            log.error("Activity archive batch failed and will be retried", error);
        }
    }

    private void archiveBatch(StreamOperations<String, Object, Object> streams,
                              List<MapRecord<String, Object, Object>> records) {
        List<ActivityArchiveEvent> events = new ArrayList<>(records.size());
        List<String> acknowledgedIds = new ArrayList<>(records.size());
        for (MapRecord<String, Object, Object> record : records) {
            try {
                events.add(toEvent(record));
                acknowledgedIds.add(record.getId().getValue());
            } catch (RuntimeException error) {
                log.error("Discarding malformed activity stream record {}", record.getId(), error);
                acknowledgedIds.add(record.getId().getValue());
            }
        }
        if (!events.isEmpty()) {
            ActivityArchiveService.ArchiveResult result = archiveService.archive(events);
            if (result.duplicated() > 0) {
                log.debug("Activity archive received {} messages, inserted {}, duplicates {}",
                    result.received(), result.inserted(), result.duplicated());
            }
        }
        if (!acknowledgedIds.isEmpty()) {
            streams.acknowledge(streamKey, group, acknowledgedIds.toArray(String[]::new));
        }
    }

    private List<MapRecord<String, Object, Object>> readPending(
            StreamOperations<String, Object, Object> streams, int count) {
        return streams.read(Consumer.from(group, consumerName),
            StreamReadOptions.empty().count(count),
            StreamOffset.create(streamKey, ReadOffset.from("0-0")));
    }

    private List<MapRecord<String, Object, Object>> readNew(
            StreamOperations<String, Object, Object> streams, int count) {
        return streams.read(Consumer.from(group, consumerName),
            StreamReadOptions.empty().count(count),
            StreamOffset.create(streamKey, ReadOffset.lastConsumed()));
    }

    private List<MapRecord<String, Object, Object>> claimStale(
            StreamOperations<String, Object, Object> streams, int count) {
        PendingMessages pending = streams.pending(streamKey, group, Range.unbounded(), count, claimIdle);
        List<RecordId> ids = new ArrayList<>();
        for (PendingMessage message : pending) {
            if (!consumerName.equals(message.getConsumerName())) {
                ids.add(message.getId());
            }
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        return streams.claim(streamKey, group, consumerName,
            XClaimOptions.minIdle(claimIdle).ids(ids));
    }

    private void ensureGroup() {
        if (groupReady) {
            return;
        }
        try {
            redisTemplate.opsForStream().createGroup(streamKey, ReadOffset.from("0-0"), group);
        } catch (DataAccessException error) {
            if (!containsMessage(error, "BUSYGROUP")) {
                throw error;
            }
        }
        groupReady = true;
    }

    private ActivityArchiveEvent toEvent(MapRecord<String, Object, Object> record) {
        Map<Object, Object> values = record.getValue();
        String eventId = required(values, "eventId");
        long userId = Long.parseLong(required(values, "userId"));
        LocalDate activityDate = LocalDate.parse(required(values, "activityDate"));
        int delta = Integer.parseInt(required(values, "delta"));
        Instant occurredAt = Instant.parse(required(values, "occurredAt"));
        return new ActivityArchiveEvent(eventId, userId, activityDate, delta, occurredAt);
    }

    private static String required(Map<Object, Object> values, String field) {
        Object value = values.get(field);
        if (value == null) {
            throw new IllegalArgumentException("Missing activity stream field: " + field);
        }
        return value.toString();
    }

    private static boolean containsMessage(Throwable error, String text) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current.getMessage() != null && current.getMessage().contains(text)) {
                return true;
            }
        }
        return false;
    }

    private static String defaultConsumerName() {
        try {
            return InetAddress.getLocalHost().getHostName() + "-" + ProcessHandle.current().pid();
        } catch (Exception ignored) {
            return "activity-" + UUID.randomUUID();
        }
    }

    private void warnRedisUnavailable(DataAccessException error) {
        long now = System.currentTimeMillis();
        long previous = lastRedisWarningAt.get();
        if (now - previous > 60_000 && lastRedisWarningAt.compareAndSet(previous, now)) {
            log.warn("Activity archive consumer cannot reach Redis: {}",
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
        }
    }
}

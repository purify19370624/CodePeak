package com.codeleap.judge;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import com.codeleap.common.BizException;
import com.codeleap.common.RedisKeyCleanup;
import com.mybatisflex.core.query.QueryWrapper;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Redis 原子准入与任务计数；MySQL 保存最终事实，Redis 由状态变更和校准任务修复。 */
@Service
public class JudgeAdmissionService {

    private static final Logger log = LoggerFactory.getLogger(JudgeAdmissionService.class);
    private static final String PREFIX = "codeleap:{judge-admission}:v1:";
    private static final String PENDING_KEY = PREFIX + "pending";
    private static final String ACTIVE_KEY = PREFIX + "active";
    private static final long BOUND_SCORE = 4_102_444_800_000L;

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> ADMIT_SCRIPT = new DefaultRedisScript<>("""
        local now = tonumber(ARGV[1])
        local rateLimit = tonumber(ARGV[2])
        local activeLimit = tonumber(ARGV[3])
        local queueLimit = tonumber(ARGV[4])
        local ticketTtl = tonumber(ARGV[5])
        local ticketId = ARGV[6]
        local userId = ARGV[7]
        redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', now)
        redis.call('ZREMRANGEBYSCORE', KEYS[3], '-inf', now)
        redis.call('ZREMRANGEBYSCORE', KEYS[4], '-inf', now)
        local rate = tonumber(redis.call('GET', KEYS[1]) or '0')
        if rate >= rateLimit then return {0, 'RATE_LIMITED'} end
        if redis.call('ZCARD', KEYS[2]) >= activeLimit then return {0, 'USER_ACTIVE_LIMIT'} end
        if redis.call('ZCARD', KEYS[3]) >= queueLimit then return {0, 'QUEUE_FULL'} end
        local count = redis.call('INCR', KEYS[1])
        if count == 1 then redis.call('EXPIRE', KEYS[1], 70) end
        local expiresAt = now + ticketTtl
        redis.call('ZADD', KEYS[2], expiresAt, ticketId)
        redis.call('ZADD', KEYS[3], expiresAt, ticketId)
        redis.call('ZADD', KEYS[4], expiresAt, ticketId)
        redis.call('HSET', KEYS[5], 'userId', userId, 'state', 'RESERVED',
            'submissionId', '', 'expiresAt', tostring(expiresAt))
        redis.call('PEXPIRE', KEYS[5], ticketTtl)
        redis.call('SET', KEYS[6], userId, 'PX', ticketTtl)
        return {1, ticketId}
        """, List.class);

    private static final RedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>("""
        redis.call('ZREM', KEYS[1], ARGV[1])
        redis.call('ZREM', KEYS[2], ARGV[1])
        redis.call('ZREM', KEYS[3], ARGV[1])
        redis.call('DEL', KEYS[4])
        redis.call('DEL', KEYS[5])
        return 1
        """, Long.class);

    private static final RedisScript<Long> BIND_SCRIPT = new DefaultRedisScript<>("""
        if redis.call('EXISTS', KEYS[5]) == 1 then return 0 end
        if redis.call('EXISTS', KEYS[1]) == 0 then return 0 end
        local state = redis.call('HGET', KEYS[1], 'state')
        if state == 'JUDGING' then
            redis.call('HSET', KEYS[1], 'submissionId', ARGV[2], 'expiresAt', ARGV[4])
        else
            redis.call('HSET', KEYS[1], 'userId', ARGV[1], 'submissionId', ARGV[2],
                'state', ARGV[3], 'expiresAt', ARGV[4])
        end
        redis.call('PERSIST', KEYS[1])
        redis.call('ZADD', KEYS[2], ARGV[4], ARGV[5])
        redis.call('ZADD', KEYS[4], ARGV[4], ARGV[5])
        redis.call('PERSIST', KEYS[6])
        if state == 'JUDGING' then
            redis.call('ZREM', KEYS[3], ARGV[5])
        else
            redis.call('ZADD', KEYS[3], ARGV[4], ARGV[5])
        end
        return 1
        """, Long.class);

    private static final RedisScript<Long> RESTORE_SCRIPT = new DefaultRedisScript<>("""
        if redis.call('EXISTS', KEYS[5]) == 1 then return 0 end
        redis.call('HSET', KEYS[1], 'userId', ARGV[1], 'submissionId', ARGV[2],
            'state', ARGV[3], 'expiresAt', ARGV[4])
        redis.call('PERSIST', KEYS[1])
        redis.call('ZADD', KEYS[2], ARGV[4], ARGV[5])
        redis.call('ZADD', KEYS[4], ARGV[4], ARGV[5])
        redis.call('PERSIST', KEYS[6])
        if ARGV[3] == 'PENDING' then
            redis.call('ZADD', KEYS[3], ARGV[4], ARGV[5])
        else
            redis.call('ZREM', KEYS[3], ARGV[5])
        end
        return 1
        """, Long.class);

    private static final RedisScript<Long> MARK_JUDGING_SCRIPT = new DefaultRedisScript<>("""
        redis.call('ZREM', KEYS[1], ARGV[1])
        redis.call('HSET', KEYS[2], 'state', 'JUDGING', 'expiresAt', ARGV[2])
        return 1
        """, Long.class);

    private static final RedisScript<Long> FINISH_SCRIPT = new DefaultRedisScript<>("""
        redis.call('ZREM', KEYS[1], ARGV[1])
        redis.call('ZREM', KEYS[2], ARGV[1])
        redis.call('ZREM', KEYS[3], ARGV[1])
        redis.call('DEL', KEYS[4])
        redis.call('SET', KEYS[5], '1', 'EX', 120)
        redis.call('DEL', KEYS[6])
        return 1
        """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final JudgeSubmissionMapper submissionMapper;
    private final MeterRegistry meterRegistry;
    private final boolean redisEnabled;
    private final Duration reservationTtl;
    private final int maxSubmissionsPerMinute;
    private final int maxActivePerUser;
    private final int maxQueueSize;
    private final AtomicBoolean warned = new AtomicBoolean(false);
    private final AtomicLong retryAfter = new AtomicLong();

    public JudgeAdmissionService(StringRedisTemplate redisTemplate,
                                 JudgeSubmissionMapper submissionMapper,
                                 MeterRegistry meterRegistry,
                                 @Value("${judge.admission.redis-enabled:true}") boolean redisEnabled,
                                 @Value("${judge.admission.reservation-ttl:30s}") Duration reservationTtl,
                                 @Value("${judge.max-submissions-per-minute:10}") int maxSubmissionsPerMinute,
                                 @Value("${judge.max-active-per-user:3}") int maxActivePerUser,
                                 @Value("${judge.max-queue-size:200}") int maxQueueSize) {
        this.redisTemplate = redisTemplate;
        this.submissionMapper = submissionMapper;
        this.meterRegistry = meterRegistry;
        this.redisEnabled = redisEnabled;
        this.reservationTtl = reservationTtl.isNegative() || reservationTtl.isZero()
            ? Duration.ofSeconds(30) : reservationTtl;
        this.maxSubmissionsPerMinute = Math.max(1, maxSubmissionsPerMinute);
        this.maxActivePerUser = Math.max(1, maxActivePerUser);
        this.maxQueueSize = Math.max(1, maxQueueSize);
    }

    /** Removes reservations, queue entries, tickets, and rate-limit counters for a deleted user. */
    public void purgeUser(Long userId, List<String> knownTicketIds) {
        if (!redisEnabled || redisTemplate == null || userId == null) {
            return;
        }
        try {
            Set<String> ticketIds = new LinkedHashSet<>();
            if (knownTicketIds != null) {
                ticketIds.addAll(knownTicketIds);
            }
            Set<String> activeTickets = redisTemplate.opsForZSet().range(activeKey(userId), 0, -1);
            if (activeTickets != null) {
                ticketIds.addAll(activeTickets);
            }
            for (String ticketId : ticketIds) {
                if (ticketId == null || ticketId.isBlank()) {
                    continue;
                }
                redisTemplate.opsForZSet().remove(PENDING_KEY, ticketId);
                redisTemplate.opsForZSet().remove(ACTIVE_KEY, ticketId);
                redisTemplate.delete(List.of(ticketKey(ticketId), ownerKey(ticketId), tombstoneKey(ticketId)));
            }
            redisTemplate.delete(activeKey(userId));
            RedisKeyCleanup.deleteByPattern(redisTemplate, PREFIX + "rate:" + userId + ":*");
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    /** 返回 null 表示 Redis 当前不可用，调用方应回退数据库准入。拒绝请求会直接抛出 429。 */
    @SuppressWarnings("unchecked")
    public AdmissionTicket acquire(Long userId) {
        if (!redisReady()) {
            return null;
        }
        String ticketId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        long minute = Instant.now().getEpochSecond() / 60;
        try {
            List<Object> result = (List<Object>) (List<?>) redisTemplate.execute(ADMIT_SCRIPT,
                List.of(rateKey(userId, minute), activeKey(userId), PENDING_KEY, ACTIVE_KEY,
                    ticketKey(ticketId), ownerKey(ticketId)),
                String.valueOf(now), String.valueOf(maxSubmissionsPerMinute),
                String.valueOf(maxActivePerUser), String.valueOf(maxQueueSize),
                String.valueOf(reservationTtl.toMillis()), ticketId, String.valueOf(userId));
            if (result == null || result.size() < 2) {
                throw new IllegalStateException("Redis admission script returned an invalid result");
            }
            if (number(result.get(0)) != 1L) {
                String reason = String.valueOf(result.get(1));
                meterRegistry.counter("judge.admission.rejected", "reason", reason).increment();
                throw rejection(reason);
            }
            meterRegistry.counter("judge.admission.allowed").increment();
            return new AdmissionTicket(ticketId, userId);
        } catch (DataAccessException | IllegalStateException e) {
            redisUnavailable(e);
            return null;
        }
    }

    public void bind(AdmissionTicket ticket, Long submissionId) {
        if (ticket == null || submissionId == null || !redisReady()) {
            return;
        }
        try {
            redisTemplate.execute(BIND_SCRIPT,
                List.of(ticketKey(ticket.id()), activeKey(ticket.userId()), PENDING_KEY, ACTIVE_KEY,
                    tombstoneKey(ticket.id()), ownerKey(ticket.id())),
                String.valueOf(ticket.userId()), String.valueOf(submissionId), "PENDING",
                String.valueOf(BOUND_SCORE), ticket.id());
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public void release(AdmissionTicket ticket) {
        if (ticket == null || !redisReady()) {
            return;
        }
        try {
            redisTemplate.execute(RELEASE_SCRIPT,
                List.of(activeKey(ticket.userId()), PENDING_KEY, ACTIVE_KEY, ticketKey(ticket.id()),
                    ownerKey(ticket.id())),
                ticket.id());
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public void markJudging(JudgeSubmission task) {
        if (task == null || task.getAdmissionTicket() == null || !redisReady()) {
            return;
        }
        try {
            redisTemplate.execute(MARK_JUDGING_SCRIPT,
                List.of(PENDING_KEY, ticketKey(task.getAdmissionTicket())),
                task.getAdmissionTicket(), String.valueOf(BOUND_SCORE));
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public void markPending(JudgeSubmission task) {
        if (task == null || task.getAdmissionTicket() == null || task.getUserId() == null || !redisReady()) {
            return;
        }
        restore(task.getAdmissionTicket(), task.getUserId(), task.getId(), JudgeStatus.PENDING.name());
    }

    public void markFinished(JudgeSubmission task) {
        if (task == null || task.getAdmissionTicket() == null || task.getUserId() == null || !redisReady()) {
            return;
        }
        try {
            redisTemplate.execute(FINISH_SCRIPT,
                List.of(activeKey(task.getUserId()), PENDING_KEY, ACTIVE_KEY,
                    ticketKey(task.getAdmissionTicket()), tombstoneKey(task.getAdmissionTicket()),
                    ownerKey(task.getAdmissionTicket())),
                task.getAdmissionTicket());
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    /** 根据 MySQL 活动任务恢复缺失票据，并清理已经结束或绑定到不存在任务的票据。 */
    @Scheduled(fixedDelayString = "${judge.admission.reconcile-interval-ms:60000}")
    void reconcile() {
        if (!redisReady()) {
            return;
        }
        List<JudgeSubmission> active;
        try {
            active = submissionMapper.selectListByQuery(QueryWrapper.create()
                .in(JudgeSubmission::getStatus, JudgeStatus.PENDING.name(), JudgeStatus.JUDGING.name()));
        } catch (DataAccessException e) {
            log.warn("Unable to reconcile judge admission counters because the database is unavailable: {}",
                e.getMostSpecificCause().getMessage());
            return;
        }
        try {
            Map<String, JudgeSubmission> byTicket = new HashMap<>();
            for (JudgeSubmission task : active) {
                if (task.getAdmissionTicket() != null) {
                    byTicket.put(task.getAdmissionTicket(), task);
                    restore(task.getAdmissionTicket(), task.getUserId(), task.getId(), task.getStatus());
                }
            }

            Set<String> candidates = new LinkedHashSet<>();
            candidates.addAll(safeRange(ACTIVE_KEY));
            candidates.addAll(safeRange(PENDING_KEY));
            for (String ticketId : candidates) {
                if (byTicket.containsKey(ticketId) || reservationStillValid(ticketId)) {
                    continue;
                }
                Map<Object, Object> values = redisTemplate.opsForHash().entries(ticketKey(ticketId));
                Object owner = values.isEmpty() ? redisTemplate.opsForValue().get(ownerKey(ticketId))
                    : values.get("userId");
                String userId = owner == null ? null : String.valueOf(owner);
                if (userId != null && userId.matches("\\d+")) {
                    redisTemplate.execute(FINISH_SCRIPT,
                        List.of(activeKey(Long.valueOf(userId)), PENDING_KEY, ACTIVE_KEY,
                            ticketKey(ticketId), tombstoneKey(ticketId), ownerKey(ticketId)), ticketId);
                } else {
                    redisTemplate.opsForZSet().remove(ACTIVE_KEY, ticketId);
                    redisTemplate.opsForZSet().remove(PENDING_KEY, ticketId);
                }
            }
        } catch (DataAccessException e) {
            redisUnavailable(e);
        } catch (Exception e) {
            log.warn("Unable to reconcile judge admission counters: {}", e.getMessage());
        }
    }

    private void restore(String ticketId, Long userId, Long submissionId, String status) {
        try {
            redisTemplate.execute(RESTORE_SCRIPT,
                List.of(ticketKey(ticketId), activeKey(userId), PENDING_KEY, ACTIVE_KEY,
                    tombstoneKey(ticketId), ownerKey(ticketId)),
                String.valueOf(userId), String.valueOf(submissionId), status,
                String.valueOf(BOUND_SCORE), ticketId);
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    private boolean reservationStillValid(String ticketId) {
        Map<Object, Object> values = redisTemplate.opsForHash().entries(ticketKey(ticketId));
        if (values.isEmpty()) {
            return false;
        }
        Object submissionId = values.get("submissionId");
        if (submissionId != null && !String.valueOf(submissionId).isBlank()) {
            return false;
        }
        Object expiresAt = values.get("expiresAt");
        return expiresAt != null && Long.parseLong(String.valueOf(expiresAt)) > System.currentTimeMillis();
    }

    private List<String> safeRange(String key) {
        Set<String> values = redisTemplate.opsForZSet().range(key, 0, -1);
        return values == null ? List.of() : new ArrayList<>(values);
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= retryAfter.get();
    }

    private void redisUnavailable(Exception e) {
        retryAfter.set(System.currentTimeMillis() + 30_000);
        meterRegistry.counter("judge.admission.redis.fallback").increment();
        if (warned.compareAndSet(false, true)) {
            log.warn("Redis judge admission unavailable, falling back to database checks: {}", e.getMessage());
        }
    }

    private static long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private static BizException rejection(String reason) {
        return switch (reason) {
            case "RATE_LIMITED" -> new BizException(HttpStatus.TOO_MANY_REQUESTS, "提交过于频繁，请稍后再试");
            case "USER_ACTIVE_LIMIT" -> new BizException(HttpStatus.TOO_MANY_REQUESTS,
                "同时排队或判题的提交不能超过配置数量");
            case "QUEUE_FULL" -> new BizException(HttpStatus.TOO_MANY_REQUESTS, "判题队列已满，请稍后再试");
            default -> new BizException(HttpStatus.SERVICE_UNAVAILABLE, "判题准入服务暂时不可用");
        };
    }

    private static String rateKey(Long userId, long minute) {
        return PREFIX + "rate:" + userId + ":" + minute;
    }

    private static String activeKey(Long userId) {
        return PREFIX + "user:" + userId + ":active";
    }

    private static String ticketKey(String ticketId) {
        return PREFIX + "ticket:" + ticketId;
    }

    private static String ownerKey(String ticketId) {
        return PREFIX + "owner:" + ticketId;
    }

    private static String tombstoneKey(String ticketId) {
        return PREFIX + "finished:" + ticketId;
    }

    public record AdmissionTicket(String id, Long userId) {
    }
}

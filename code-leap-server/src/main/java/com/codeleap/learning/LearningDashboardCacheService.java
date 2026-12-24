package com.codeleap.learning;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import com.codeleap.common.RedisKeyCleanup;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tools.jackson.databind.ObjectMapper;

/**
 * 学习仪表盘使用代次 Key 缓存。单次 Lua 完成代次与值读取，另用短时本地缓存消除重复打开页面的网络往返。
 */
@Service
public class LearningDashboardCacheService {

    private static final Logger log = LoggerFactory.getLogger(LearningDashboardCacheService.class);
    private static final String PREFIX = "codeleap:{learning}:v2:";
    private static final String CATALOG_GENERATION_KEY = PREFIX + "catalog-generation";
    private static final Duration GENERATION_TTL = Duration.ofDays(30);
    private static final Duration LOCAL_TTL = Duration.ofSeconds(3);

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> FETCH_SCRIPT = new DefaultRedisScript<>("""
        local userGeneration = redis.call('GET', KEYS[1]) or '0'
        local catalogGeneration = redis.call('GET', KEYS[2]) or '0'
        local cacheKey = ARGV[1] .. 'dashboard:' .. ARGV[2] .. ':' .. userGeneration .. ':' .. catalogGeneration
        return {userGeneration, catalogGeneration, redis.call('GET', cacheKey) or ''}
        """, List.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Counter hits;
    private final Counter misses;
    private final Counter localHits;
    private final Counter invalidations;
    private final Counter redisFailures;
    private final Timer loadTimer;
    private final boolean redisEnabled;
    private final Duration ttl;
    private final Duration localTtl;
    private final AtomicBoolean warned = new AtomicBoolean(false);
    private final AtomicBoolean pendingCatalogInvalidation = new AtomicBoolean(false);
    private final AtomicLong retryAfter = new AtomicLong();
    private final Map<Long, LocalEntry> localCache = new ConcurrentHashMap<>();
    private final Map<String, CompletableFuture<LearningModels.DashboardVO>> inFlight =
        new ConcurrentHashMap<>();

    public LearningDashboardCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                         MeterRegistry meterRegistry,
                                         @Value("${learning.dashboard-cache.enabled:true}") boolean redisEnabled,
                                         @Value("${learning.dashboard-cache.ttl:45s}") Duration ttl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.hits = meterRegistry.counter("learning.dashboard.cache.hit");
        this.misses = meterRegistry.counter("learning.dashboard.cache.miss");
        this.localHits = meterRegistry.counter("learning.dashboard.cache.local.hit");
        this.invalidations = meterRegistry.counter("learning.dashboard.cache.invalidations");
        this.redisFailures = meterRegistry.counter("learning.dashboard.cache.redis.failure");
        this.loadTimer = meterRegistry.timer("learning.dashboard.cache.load.duration");
        this.redisEnabled = redisEnabled;
        this.ttl = ttl.isNegative() ? Duration.ZERO : ttl;
        this.localTtl = this.ttl.isZero() ? Duration.ZERO
            : (this.ttl.compareTo(LOCAL_TTL) < 0 ? this.ttl : LOCAL_TTL);
    }

    public LearningModels.DashboardVO getOrLoad(Long userId, Supplier<LearningModels.DashboardVO> loader) {
        if (userId == null || !redisEnabled || ttl.isZero()) {
            return loader.get();
        }
        LocalEntry local = localCache.get(userId);
        if (local != null && local.expiresAt() > System.currentTimeMillis()) {
            hits.increment();
            localHits.increment();
            return local.value();
        }
        localCache.remove(userId, local);
        if (!redisEnabled || redisTemplate == null) {
            return loader.get();
        }
        if (!flushPendingInvalidation()) {
            return loader.get();
        }

        CacheLookup lookup;
        try {
            lookup = lookup(userId);
        } catch (DataAccessException | IllegalStateException e) {
            redisUnavailable(e);
            return loader.get();
        }
        boolean corrupted = false;
        if (!lookup.value().isEmpty()) {
            try {
                LearningModels.DashboardVO value =
                    objectMapper.readValue(lookup.value(), LearningModels.DashboardVO.class);
                hits.increment();
                rememberLocal(userId, value);
                return value;
            } catch (Exception ignored) {
                // Corrupt entries are deleted below and rebuilt from the database.
                corrupted = true;
            }
        }
        if (corrupted) {
            try {
                redisTemplate.delete(lookup.key());
            } catch (DataAccessException e) {
                redisUnavailable(e);
            }
        }
        misses.increment();
        return loadCoalesced(userId, lookup.key(), loader);
    }

    public void invalidateUserAfterCommit(Long userId) {
        if (userId == null) {
            return;
        }
        localCache.remove(userId);
        afterCommit(() -> increment(userGenerationKey(userId)));
    }

    /** Deletes dashboard values and generation markers instead of leaving them for their TTL. */
    public void purgeUser(Long userId) {
        if (userId == null) {
            return;
        }
        localCache.remove(userId);
        inFlight.keySet().removeIf(key -> key.startsWith(PREFIX + "dashboard:" + userId + ":"));
        if (!redisEnabled || redisTemplate == null) {
            return;
        }
        RedisKeyCleanup.deleteByPattern(redisTemplate, PREFIX + "dashboard:" + userId + ":*");
        try {
            redisTemplate.delete(userGenerationKey(userId));
        } catch (DataAccessException e) {
            redisUnavailable(e);
        }
    }

    public void invalidateCatalogAfterCommit() {
        localCache.clear();
        afterCommit(() -> increment(CATALOG_GENERATION_KEY));
    }

    @SuppressWarnings("unchecked")
    private CacheLookup lookup(Long userId) {
        List<Object> result = (List<Object>) (List<?>) redisTemplate.execute(FETCH_SCRIPT,
            List.of(userGenerationKey(userId), CATALOG_GENERATION_KEY), PREFIX, String.valueOf(userId));
        if (result == null || result.size() < 3) {
            throw new IllegalStateException("Redis dashboard cache script returned an invalid result");
        }
        String userGeneration = String.valueOf(result.get(0));
        String catalogGeneration = String.valueOf(result.get(1));
        String value = result.get(2) == null ? "" : String.valueOf(result.get(2));
        return new CacheLookup(cacheKey(userId, userGeneration, catalogGeneration), value);
    }

    private LearningModels.DashboardVO loadCoalesced(Long userId, String cacheKey,
                                                      Supplier<LearningModels.DashboardVO> loader) {
        CompletableFuture<LearningModels.DashboardVO> mine = new CompletableFuture<>();
        CompletableFuture<LearningModels.DashboardVO> existing = inFlight.putIfAbsent(cacheKey, mine);
        if (existing != null) {
            try {
                return existing.join();
            } catch (CompletionException e) {
                if (e.getCause() instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw e;
            }
        }
        try {
            LearningModels.DashboardVO value = loadTimer.record(loader);
            store(userId, cacheKey, value);
            mine.complete(value);
            return value;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(cacheKey, mine);
        }
    }

    private void store(Long userId, String cacheKey, LearningModels.DashboardVO value) {
        try {
            redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(value), ttlWithJitter());
            rememberLocal(userId, value);
        } catch (DataAccessException e) {
            redisUnavailable(e);
            rememberLocal(userId, value);
        } catch (Exception e) {
            log.debug("Unable to serialize learning dashboard cache for {}", cacheKey);
        }
    }

    private void rememberLocal(Long userId, LearningModels.DashboardVO value) {
        if (!localTtl.isZero()) {
            localCache.put(userId, new LocalEntry(value, System.currentTimeMillis() + localTtl.toMillis()));
        }
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
            && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    private void increment(String key) {
        invalidations.increment();
        if (!redisReady()) {
            pendingCatalogInvalidation.set(true);
            return;
        }
        try {
            redisTemplate.opsForValue().increment(key);
            redisTemplate.expire(key, GENERATION_TTL);
        } catch (DataAccessException e) {
            pendingCatalogInvalidation.set(true);
            redisUnavailable(e);
        }
    }

    private boolean flushPendingInvalidation() {
        if (!pendingCatalogInvalidation.get()) {
            return true;
        }
        try {
            redisTemplate.opsForValue().increment(CATALOG_GENERATION_KEY);
            redisTemplate.expire(CATALOG_GENERATION_KEY, GENERATION_TTL);
            pendingCatalogInvalidation.set(false);
            localCache.clear();
            return true;
        } catch (DataAccessException e) {
            redisUnavailable(e);
            return false;
        }
    }

    private Duration ttlWithJitter() {
        long millis = ttl.toMillis();
        long jitter = Math.max(1, millis / 10);
        long adjusted = millis + ThreadLocalRandom.current().nextLong(-jitter, jitter + 1);
        return Duration.ofMillis(Math.max(1000, adjusted));
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= retryAfter.get();
    }

    private void redisUnavailable(Exception e) {
        redisFailures.increment();
        retryAfter.set(System.currentTimeMillis() + 30_000);
        if (warned.compareAndSet(false, true)) {
            log.warn("Redis learning dashboard cache unavailable, using the database: {}", e.getMessage());
        }
    }

    private static String cacheKey(Long userId, String userGeneration, String catalogGeneration) {
        return PREFIX + "dashboard:" + userId + ":" + userGeneration + ":" + catalogGeneration;
    }

    private static String userGenerationKey(Long userId) {
        return PREFIX + "user-generation:" + userId;
    }

    private record CacheLookup(String key, String value) {
    }

    private record LocalEntry(LearningModels.DashboardVO value, long expiresAt) {
    }
}

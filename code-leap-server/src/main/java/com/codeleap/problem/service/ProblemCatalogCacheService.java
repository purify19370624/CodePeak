package com.codeleap.problem.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Public problem snapshots use a generation key so publish/tag changes invalidate atomically. */
@Service
public class ProblemCatalogCacheService {

    private static final Logger log = LoggerFactory.getLogger(ProblemCatalogCacheService.class);
    // v2 起详情缓存包含完整 I/O 模板，避免命中旧版函数式模板缓存。
    private static final String PREFIX = "codeleap:catalog:v2:";
    private static final String GENERATION_KEY = PREFIX + "generation";
    private static final Duration LOCAL_TTL = Duration.ofSeconds(3);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final boolean redisEnabled;
    private final Duration defaultTtl;
    private final Duration localTtl;
    private final AtomicBoolean warned = new AtomicBoolean(false);
    private final AtomicBoolean pendingInvalidation = new AtomicBoolean(false);
    private final AtomicLong retryAfter = new AtomicLong();
    private final Map<String, CompletableFuture<Object>> inFlight = new ConcurrentHashMap<>();
    private final Map<String, LocalEntry> localCache = new ConcurrentHashMap<>();

    public ProblemCatalogCacheService(StringRedisTemplate redisTemplate, ObjectMapper objectMapper,
                                      @Value("${problem.cache.redis-enabled:true}") boolean redisEnabled,
                                      @Value("${problem.cache.ttl:10m}") Duration defaultTtl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.redisEnabled = redisEnabled;
        this.defaultTtl = defaultTtl.isNegative() ? Duration.ZERO : defaultTtl;
        this.localTtl = this.defaultTtl.isZero() ? Duration.ZERO
            : (this.defaultTtl.compareTo(LOCAL_TTL) < 0 ? this.defaultTtl : LOCAL_TTL);
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrLoad(String kind, String signature, TypeReference<T> type, Supplier<T> loader) {
        if (!redisEnabled || defaultTtl.isZero()) {
            return loader.get();
        }
        String localKey = kind + ":" + signature;
        LocalEntry local = localCache.get(localKey);
        if (local != null && local.expiresAt() > System.currentTimeMillis()) {
            return (T) local.value();
        }
        localCache.remove(localKey, local);
        if (!redisReady()) {
            return loader.get();
        }
        if (!applyPendingInvalidation()) {
            return loader.get();
        }
        String cacheKey;
        try {
            String generation = currentGeneration();
            cacheKey = PREFIX + generation + ":" + kind + ":" + digest(signature);
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                try {
                    T value = objectMapper.readValue(cached, type);
                    rememberLocal(localKey, value);
                    return value;
                } catch (Exception corrupted) {
                    redisTemplate.delete(cacheKey);
                }
            }
        } catch (DataAccessException e) {
            redisUnavailable(e);
            return loader.get();
        }
        T value = loadCoalesced(cacheKey, type, loader);
        rememberLocal(localKey, value);
        return value;
    }

    public void invalidateAfterCommit() {
        if (TransactionSynchronizationManager.isActualTransactionActive()
            && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    invalidate();
                }
            });
            return;
        }
        invalidate();
    }

    public void invalidate() {
        localCache.clear();
        if (!redisEnabled || redisTemplate == null) {
            return;
        }
        if (!redisReady()) {
            pendingInvalidation.set(true);
            return;
        }
        try {
            redisTemplate.opsForValue().increment(GENERATION_KEY);
        } catch (DataAccessException e) {
            pendingInvalidation.set(true);
            redisUnavailable(e);
        }
    }

    private boolean applyPendingInvalidation() {
        if (!pendingInvalidation.get()) {
            return true;
        }
        try {
            redisTemplate.opsForValue().increment(GENERATION_KEY);
            pendingInvalidation.set(false);
            localCache.clear();
            return true;
        } catch (DataAccessException e) {
            redisUnavailable(e);
            return false;
        }
    }

    private <T> T loadCoalesced(String cacheKey, TypeReference<T> type, Supplier<T> loader) {
        CompletableFuture<Object> mine = new CompletableFuture<>();
        CompletableFuture<Object> existing = inFlight.putIfAbsent(cacheKey, mine);
        if (existing != null) {
            try {
                @SuppressWarnings("unchecked")
                T value = (T) existing.join();
                return value;
            } catch (CompletionException e) {
                if (e.getCause() instanceof RuntimeException runtime) {
                    throw runtime;
                }
                throw e;
            }
        }
        try {
            T value = loader.get();
            try {
                Duration ttl = ttlWithJitter();
                redisTemplate.opsForValue().set(cacheKey, objectMapper.writeValueAsString(value), ttl);
            } catch (DataAccessException e) {
                redisUnavailable(e);
            } catch (Exception e) {
                log.debug("Unable to serialize problem cache entry for {}", cacheKey);
            }
            mine.complete(value);
            return value;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e);
            throw e;
        } finally {
            inFlight.remove(cacheKey, mine);
        }
    }

    private String currentGeneration() {
        String value = redisTemplate.opsForValue().get(GENERATION_KEY);
        if (value != null) {
            return value;
        }
        redisTemplate.opsForValue().setIfAbsent(GENERATION_KEY,
            Long.toString(ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE)));
        String initialized = redisTemplate.opsForValue().get(GENERATION_KEY);
        return initialized == null ? "1" : initialized;
    }

    private Duration ttlWithJitter() {
        long millis = defaultTtl.toMillis();
        long jitter = Math.max(1, millis / 10);
        long adjusted = millis + ThreadLocalRandom.current().nextLong(-jitter, jitter + 1);
        return Duration.ofMillis(Math.max(1000, adjusted));
    }

    private void rememberLocal(String key, Object value) {
        if (!localTtl.isZero()) {
            localCache.put(key, new LocalEntry(value, System.currentTimeMillis() + localTtl.toMillis()));
        }
    }

    private boolean redisReady() {
        return redisEnabled && redisTemplate != null && System.currentTimeMillis() >= retryAfter.get();
    }

    private void redisUnavailable(DataAccessException e) {
        retryAfter.set(System.currentTimeMillis() + 30_000);
        if (warned.compareAndSet(false, true)) {
            log.warn("Redis problem cache unavailable, using the database: {}", e.getMessage());
        }
    }

    private static String digest(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }

    private record LocalEntry(Object value, long expiresAt) {
    }
}

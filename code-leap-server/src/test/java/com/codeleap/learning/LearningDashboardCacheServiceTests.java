package com.codeleap.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class LearningDashboardCacheServiceTests {

    @Mock StringRedisTemplate redisTemplate;
    @Mock ValueOperations<String, String> values;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(values);
    }

    @Test
    void disabledCacheNeverTouchesRedis() {
        LearningDashboardCacheService service = new LearningDashboardCacheService(
            redisTemplate, objectMapper, new SimpleMeterRegistry(), false, Duration.ofSeconds(45));
        LearningModels.DashboardVO expected = dashboard(7, 3);

        assertEquals(expected, service.getOrLoad(42L, () -> expected));
        verifyNoInteractions(redisTemplate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void returnsSerializedDashboardOnCacheHit() throws Exception {
        LearningModels.DashboardVO expected = dashboard(6, 2);
        doReturn(List.of("3", "5", objectMapper.writeValueAsString(expected))).when(redisTemplate)
            .execute(any(RedisScript.class), anyList(), any(Object[].class));
        LearningDashboardCacheService service = new LearningDashboardCacheService(
            redisTemplate, objectMapper, new SimpleMeterRegistry(), true, Duration.ofSeconds(45));

        LearningModels.DashboardVO actual = service.getOrLoad(42L, () -> {
            throw new AssertionError("cache hit should not execute the database loader");
        });

        assertEquals(expected, actual);
    }

    @Test
    @SuppressWarnings("unchecked")
    void coalescesConcurrentCacheMissesForTheSameUser() throws Exception {
        doReturn(List.of("0", "0", "")).when(redisTemplate)
            .execute(any(RedisScript.class), anyList(), any(Object[].class));
        LearningDashboardCacheService service = new LearningDashboardCacheService(
            redisTemplate, objectMapper, new SimpleMeterRegistry(), true, Duration.ofSeconds(45));
        LearningModels.DashboardVO expected = dashboard(4, 1);
        AtomicInteger loads = new AtomicInteger();
        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<LearningModels.DashboardVO>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return service.getOrLoad(42L, () -> {
                        loads.incrementAndGet();
                        try {
                            Thread.sleep(150);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(e);
                        }
                        return expected;
                    });
                }));
            }
            ready.await();
            start.countDown();
            for (Future<LearningModels.DashboardVO> future : futures) {
                assertEquals(expected, future.get());
            }
            assertEquals(1, loads.get());
        } finally {
            pool.shutdownNow();
        }
    }

    private static LearningModels.DashboardVO dashboard(int studied, int mastered) {
        return new LearningModels.DashboardVO(studied, mastered, 0, studied - mastered,
            List.of(), List.of(new LearningModels.NextProblemVO(12L, "两数之和", 1, "继续练习")));
    }
}

package com.codeleap.problem.service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProblemCatalogCacheServiceTests {

    private static final String GENERATION_KEY = "codeleap:catalog:v2:generation";

    @Test
    @SuppressWarnings("unchecked")
    void cachesPublicDataAndInvalidatesByBumpingTheGeneration() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(operations);
        when(operations.get(GENERATION_KEY)).thenReturn("1");
        when(operations.get(anyString())).thenReturn(null);
        ProblemCatalogCacheService cache = new ProblemCatalogCacheService(
            redis, new ObjectMapper(), true, Duration.ofMinutes(10));
        AtomicInteger loads = new AtomicInteger();

        String first = cache.getOrLoad("detail", "42", new TypeReference<String>() { }, () -> {
            loads.incrementAndGet();
            return "loaded";
        });

        assertEquals("loaded", first);
        assertEquals(1, loads.get());
        verify(operations).set(anyString(), eq("\"loaded\""), any(Duration.class));

        cache.invalidate();
        verify(operations).increment(GENERATION_KEY);
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToTheLoaderWhenRedisIsDisabled() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(operations);
        ProblemCatalogCacheService cache = new ProblemCatalogCacheService(
            redis, new ObjectMapper(), false, Duration.ofMinutes(10));

        String value = cache.getOrLoad("tags", "all", new TypeReference<String>() { }, () -> "database");

        assertEquals("database", value);
        verify(redis, org.mockito.Mockito.never()).opsForValue();
    }
}

package com.codeleap.recommendation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import tools.jackson.databind.ObjectMapper;

class RecommendationCacheServiceTests {
    @SuppressWarnings("unchecked")
    @Test
    void writesFullRecommendationJsonToRedisAndReadsItBack() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        RecommendationResultVO result = mock(RecommendationResultVO.class);
        Duration ttl = Duration.ofHours(24);
        when(redis.opsForValue()).thenReturn(values);
        when(objectMapper.writeValueAsString(result)).thenReturn("{\"cached\":true}");
        when(values.get("codeleap:recommendation:user:9")).thenReturn("{\"cached\":true}");
        when(objectMapper.readValue("{\"cached\":true}", RecommendationResultVO.class)).thenReturn(result);

        RecommendationCacheService service = new RecommendationCacheService(redis, objectMapper, true, ttl);

        assertTrue(service.put(9L, result));
        verify(values).set("codeleap:recommendation:user:9", "{\"cached\":true}", ttl);
        assertSame(result, service.get(9L));
    }

    @SuppressWarnings("unchecked")
    @Test
    void reportsFailureWhenRedisIsUnavailableSoQueueIsRetried() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        RecommendationResultVO result = mock(RecommendationResultVO.class);
        when(redis.opsForValue()).thenReturn(values);
        when(objectMapper.writeValueAsString(result)).thenReturn("{}");
        doThrow(new DataAccessException("redis down") { }).when(values)
            .set(eq("codeleap:recommendation:user:10"), anyString(), eq(Duration.ofMinutes(30)));

        RecommendationCacheService service = new RecommendationCacheService(
            redis, objectMapper, true, Duration.ofMinutes(30));

        assertFalse(service.put(10L, result));
    }
}

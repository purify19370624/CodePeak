package com.codeleap.judge;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JudgeResultCacheServiceTests {

    @Test
    @SuppressWarnings("unchecked")
    void roundTripsOnlyCompletedResultsByUserAndSubmission() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(operations);
        ObjectMapper mapper = new ObjectMapper();
        JudgeResultCacheService cache = new JudgeResultCacheService(
            redis, mapper, true, Duration.ofMinutes(30));
        List<JudgeCaseResultVO> cases = List.of(new JudgeCaseResultVO(
            1, "WA", 3, 4, "第 1 个测试点答案错误", "1 2\n", "5\n", "3\n"));
        JudgeVO completed = new JudgeVO(42L, 9L, "cpp", "AC", 3, 4, null,
            null, null, null, "code", cases);

        cache.put(7L, completed);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(operations).set(key.capture(), json.capture(), eq(Duration.ofMinutes(30)));
        assertEquals("codeleap:judge:result:7:42", key.getValue());
        when(operations.get(key.getValue())).thenReturn(json.getValue());
        JudgeVO cached = cache.get(7L, 42L);
        assertEquals(completed, cached);
        assertEquals("1 2\n", cached.cases().get(0).input());
        assertEquals("5\n", cached.cases().get(0).actualOutput());
        assertEquals("3\n", cached.cases().get(0).expectedOutput());

        JudgeVO running = new JudgeVO(43L, 9L, "cpp", "JUDGING", 0, 0, null,
            null, null, null, "code", List.of());
        cache.put(7L, running);
        verify(operations, never()).set(eq("codeleap:judge:result:7:43"),
            org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(Duration.class));
        assertNull(cache.get(8L, 42L));
    }
}

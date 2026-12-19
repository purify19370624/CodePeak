package com.codeleap.problem.service;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DailyRecommendationLockTests {

    @Test
    @SuppressWarnings("unchecked")
    void usesSetNxWithTtlSoOnlyOneInstanceAcquiresTheDailyLock() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        LocalDate date = LocalDate.of(2026, 12, 19);
        when(values.setIfAbsent(eq("codeleap:daily-recommend:20261219:lock"), anyString(), eq(Duration.ofMinutes(5))))
            .thenReturn(true, false);
        DailyRecommendationLock lock = new DailyRecommendationLock(redis, true, Duration.ofMinutes(5));

        String firstOwner = lock.tryAcquire(date);
        String secondOwner = lock.tryAcquire(date);

        assertThat(firstOwner).isNotBlank();
        assertThat(secondOwner).isNull();
    }
}

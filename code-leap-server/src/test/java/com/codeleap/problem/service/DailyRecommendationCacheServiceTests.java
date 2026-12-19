package com.codeleap.problem.service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.DailyRecommendationConfig;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DailyRecommendationCacheServiceTests {

    @Test
    @SuppressWarnings("unchecked")
    void writesConfigAndCandidatePoolWithA25HourTtl() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        DailyRecommendationCacheService cache = new DailyRecommendationCacheService(
            redis, new ObjectMapper(), true, Duration.ofHours(25));
        LocalDate date = LocalDate.of(2026, 12, 19);
        DailyRecommendationConfig config = new DailyRecommendationConfig(
            date, 2, 100, DailyProblemVO.VOLUME_SMOOTHED, 1, date.minusDays(1), 1);
        DailyProblemRow candidate = new DailyProblemRow();
        candidate.setId(1L);
        candidate.setTitle("题目");
        candidate.setDifficulty(2);
        candidate.setType("PROGRAMMING");

        cache.write(date, config, List.of(candidate));

        verify(values).set(eq("codeleap:daily-recommend:20261219:config"), anyString(), eq(Duration.ofHours(25)));
        verify(values).set(eq("codeleap:daily-recommend:20261219:candidates"), anyString(), eq(Duration.ofHours(25)));
    }
}

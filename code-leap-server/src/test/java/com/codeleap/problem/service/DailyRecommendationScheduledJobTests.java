package com.codeleap.problem.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.DailyRecommendationConfig;
import com.codeleap.problem.dto.DailyRecommendationPlan;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DailyRecommendationScheduledJobTests {

    private static final Clock CLOCK = Clock.fixed(
        Instant.parse("2026-12-19T04:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    @Test
    void doesNothingWhenAnotherInstanceOwnsTheDailyLock() {
        DailyRecommendationTaskService task = mock(DailyRecommendationTaskService.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        DailyRecommendationLock lock = mock(DailyRecommendationLock.class);
        when(lock.tryAcquire(TODAY)).thenReturn(null);

        assertThat(new DailyRecommendationScheduledJob(task, cache, lock, CLOCK, true).runFor(TODAY)).isFalse();
        verify(task, never()).rebuild(TODAY);
        verify(cache, never()).write(org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void lockOwnerRebuildsMysqlThenRefreshesRedisAndReleasesLock() {
        DailyRecommendationTaskService task = mock(DailyRecommendationTaskService.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        DailyRecommendationLock lock = mock(DailyRecommendationLock.class);
        DailyRecommendationConfig config = new DailyRecommendationConfig(
            TODAY, 2, 100, DailyProblemVO.VOLUME_SMOOTHED, 1, TODAY.minusDays(1), 3);
        DailyRecommendationPlan plan = new DailyRecommendationPlan(config, List.of());
        when(lock.tryAcquire(TODAY)).thenReturn("owner-token");
        when(task.rebuild(TODAY)).thenReturn(plan);

        assertThat(new DailyRecommendationScheduledJob(task, cache, lock, CLOCK, true).runFor(TODAY)).isTrue();
        verify(task).rebuild(TODAY);
        verify(cache).write(TODAY, config, plan.candidates());
        verify(lock).release(TODAY, "owner-token");
    }

    @Test
    void applicationReadyRebuildsCurrentDayAfterRestart() {
        DailyRecommendationTaskService task = mock(DailyRecommendationTaskService.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        DailyRecommendationLock lock = mock(DailyRecommendationLock.class);
        DailyRecommendationConfig config = new DailyRecommendationConfig(
            TODAY, 1, 100, DailyProblemVO.YESTERDAY_TOP, 1, TODAY.minusDays(1), 3);
        DailyRecommendationPlan plan = new DailyRecommendationPlan(config, List.of());
        when(lock.tryAcquire(TODAY)).thenReturn("startup-token");
        when(task.rebuild(TODAY)).thenReturn(plan);

        new DailyRecommendationScheduledJob(task, cache, lock, CLOCK, true).runOnStartup();

        verify(task).rebuild(TODAY);
        verify(cache).write(TODAY, config, plan.candidates());
        verify(lock).release(TODAY, "startup-token");
    }
}

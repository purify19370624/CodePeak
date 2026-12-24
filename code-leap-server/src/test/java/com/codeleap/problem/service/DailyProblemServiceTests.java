package com.codeleap.problem.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.DailyRecommendationConfig;
import com.codeleap.problem.dto.DailyRecommendationConfigRow;
import com.codeleap.problem.mapper.DailyRecommendationMapper;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DailyProblemServiceTests {

    private static final Clock CLOCK = Clock.fixed(
        Instant.parse("2026-12-19T04:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    @Test
    void cacheHitReadsOnlyRedisAndReturnsNPersistedCandidates() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        DailyRecommendationConfig config = config(TODAY, 2, DailyProblemVO.VOLUME_SMOOTHED, TODAY.minusDays(1));
        when(cache.read(TODAY)).thenReturn(new DailyRecommendationCacheService.CacheSnapshot(config, candidates()));

        DailyProblemVO result = service(mapper, cache).daily();

        assertThat(result.limitN()).isEqualTo(2);
        assertThat(result.recommendations()).hasSize(2);
        assertThat(result.source()).isEqualTo("REDIS");
        assertThat(result.basis()).isEqualTo(DailyProblemVO.VOLUME_SMOOTHED);
        verifyNoInteractions(mapper);
    }

    @Test
    void cacheMissFallsBackToTodayConfigAndCandidatePoolInMysql() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        when(cache.read(TODAY)).thenReturn(null);
        when(mapper.selectConfigByDate(TODAY)).thenReturn(configRow(TODAY, 3, DailyProblemVO.VOLUME_SMOOTHED));

        DailyProblemVO result = service(mapper, cache).daily();

        assertThat(result.limitN()).isEqualTo(3);
        assertThat(result.source()).isEqualTo("MYSQL");
        assertThat(result.recommendations()).hasSize(3);
        verify(mapper, never()).selectPreviousConfig(TODAY);
    }

    @Test
    void missingTodayConfigReusesPreviousConfigAsFinalFallback() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        when(cache.read(TODAY)).thenReturn(null);
        when(mapper.selectConfigByDate(TODAY)).thenReturn(null);
        when(mapper.selectPreviousConfig(TODAY))
            .thenReturn(configRow(TODAY.minusDays(1), 2, DailyProblemVO.COLD_START));

        DailyProblemVO result = service(mapper, cache).daily();

        assertThat(result.limitN()).isEqualTo(2);
        assertThat(result.basis()).isEqualTo(DailyProblemVO.REUSE_PREVIOUS);
        assertThat(result.sourceDate()).isEqualTo(TODAY.minusDays(1));
        assertThat(result.source()).isEqualTo("MYSQL_FALLBACK");
    }

    @Test
    void yesterdayTopConfigUsesSubmissionRankingFromMysqlWithoutReshuffling() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        DailyRecommendationCacheService cache = mock(DailyRecommendationCacheService.class);
        DailyRecommendationConfigRow row = configRow(TODAY, 1, DailyProblemVO.YESTERDAY_TOP);
        when(cache.read(TODAY)).thenReturn(null);
        when(mapper.selectConfigByDate(TODAY)).thenReturn(row);
        when(mapper.selectTopProblemIds(TODAY.minusDays(1), 1)).thenReturn(List.of(2L));

        DailyProblemVO result = service(mapper, cache).daily();

        assertThat(result.id()).isEqualTo(2L);
        assertThat(result.recommendations()).extracting(item -> item.id()).containsExactly(2L);
        verify(mapper).selectTopProblemIds(TODAY.minusDays(1), 1);
    }

    private static DailyProblemService service(DailyRecommendationMapper mapper,
                                               DailyRecommendationCacheService cache) {
        DailyRecommendationCandidateService candidates = mock(DailyRecommendationCandidateService.class);
        when(candidates.loadPublished()).thenReturn(candidates());
        return new DailyProblemService(mapper, candidates, cache, CLOCK, 1, 1, 5);
    }

    private static DailyRecommendationConfig config(LocalDate date, int limit, String mode, LocalDate sourceDate) {
        return new DailyRecommendationConfig(date, limit, 100, mode, 1, sourceDate, 3);
    }

    private static DailyRecommendationConfigRow configRow(LocalDate date, int limit, String mode) {
        DailyRecommendationConfigRow row = new DailyRecommendationConfigRow();
        row.setConfigDate(date);
        row.setLimitN(limit);
        row.setYesterdaySubmissions(100L);
        row.setAlgorithmMode(mode);
        row.setPreviousLimitN(1);
        row.setSourceDate(date.minusDays(1));
        row.setCandidateCount(3);
        return row;
    }

    private static List<DailyProblemRow> candidates() {
        return List.of(candidate(1, "一"), candidate(2, "二"), candidate(3, "三"));
    }

    private static DailyProblemRow candidate(long id, String title) {
        DailyProblemRow row = new DailyProblemRow();
        row.setId(id);
        row.setTitle(title);
        row.setDifficulty(1);
        row.setType("PROGRAMMING");
        return row;
    }
}

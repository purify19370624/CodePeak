package com.codeleap.problem.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemStatRow;
import com.codeleap.problem.dto.DailyProblemVO;
import com.codeleap.problem.dto.DailyRecommendationConfigRow;
import com.codeleap.problem.dto.DailyRecommendationPlan;
import com.codeleap.problem.mapper.DailyRecommendationMapper;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DailyRecommendationTaskServiceTests {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T04:00:00Z"), ZONE);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 18, 0, 0);
    private static final LocalDateTime END = LocalDateTime.of(2026, 12, 19, 0, 0);

    @Test
    void aggregatesYesterdayAndSmoothsTodayLimit() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        when(mapper.countSubmissions(START, END)).thenReturn(100L);
        when(mapper.selectProblemStats(START, END)).thenReturn(List.of(stat(1L, 30, 12), stat(2L, 70, 20)));
        when(mapper.selectPreviousConfig(TODAY)).thenReturn(previous(1, TODAY.minusDays(1)));
        DailyRecommendationTaskService service = service(mapper);

        DailyRecommendationPlan plan = service.rebuild(TODAY);

        // raw target = ceil(100 / 20) = 5; smoothed = round(1 * 0.7 + 5 * 0.3) = 2
        assertThat(plan.config().limitN()).isEqualTo(2);
        assertThat(plan.config().algorithmMode()).isEqualTo(DailyProblemVO.YESTERDAY_TOP);
        assertThat(plan.config().yesterdaySubmissions()).isEqualTo(100);
        assertThat(plan.candidates()).extracting(DailyProblemRow::getId).containsExactly(2L, 1L);
        verify(mapper).upsertDailyStat(TODAY.minusDays(1), 1L, 30, 12);
        verify(mapper).upsertDailyStat(TODAY.minusDays(1), 2L, 70, 20);
        verify(mapper).upsertConfig(TODAY, 2, 100, DailyProblemVO.YESTERDAY_TOP,
            1, TODAY.minusDays(1), 2);
    }

    @Test
    void usesDefaultLimitForColdStartWhenYesterdayHadNoSubmissions() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        when(mapper.countSubmissions(START, END)).thenReturn(0L);
        when(mapper.selectProblemStats(START, END)).thenReturn(List.of());
        when(mapper.selectPreviousConfig(TODAY)).thenReturn(null);
        DailyRecommendationPlan plan = service(mapper).rebuild(TODAY);

        assertThat(plan.config().limitN()).isEqualTo(1);
        assertThat(plan.config().algorithmMode()).isEqualTo(DailyProblemVO.COLD_START);
        assertThat(plan.config().sourceDate()).isEqualTo(TODAY.minusDays(1));
        verify(mapper, never()).upsertDailyStat(org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void reusesPreviousLimitWhenAggregatedDataIsIncomplete() {
        DailyRecommendationMapper mapper = mock(DailyRecommendationMapper.class);
        when(mapper.countSubmissions(START, END)).thenReturn(30L);
        when(mapper.selectProblemStats(START, END)).thenReturn(List.of(stat(1L, 20, 8)));
        when(mapper.selectPreviousConfig(TODAY)).thenReturn(previous(4, TODAY.minusDays(2)));
        DailyRecommendationPlan plan = service(mapper).rebuild(TODAY);

        assertThat(plan.config().limitN()).isEqualTo(4);
        assertThat(plan.config().algorithmMode()).isEqualTo(DailyProblemVO.REUSE_PREVIOUS);
        assertThat(plan.config().sourceDate()).isEqualTo(TODAY.minusDays(2));
        verify(mapper, never()).upsertDailyStat(org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(),
            org.mockito.ArgumentMatchers.anyLong());
    }

    private static DailyRecommendationTaskService service(DailyRecommendationMapper mapper) {
        DailyRecommendationCandidateService candidates = mock(DailyRecommendationCandidateService.class);
        when(candidates.loadPublished()).thenReturn(candidates());
        return new DailyRecommendationTaskService(mapper, candidates, CLOCK, 1, 1, 5, 20, 0.3);
    }

    private static DailyProblemStatRow stat(long problemId, long count, long users) {
        DailyProblemStatRow row = new DailyProblemStatRow();
        row.setProblemId(problemId);
        row.setSubmissionCount(count);
        row.setUserCount(users);
        return row;
    }

    private static DailyRecommendationConfigRow previous(int limitN, LocalDate date) {
        DailyRecommendationConfigRow row = new DailyRecommendationConfigRow();
        row.setConfigDate(date);
        row.setLimitN(limitN);
        row.setYesterdaySubmissions(50L);
        row.setAlgorithmMode(DailyProblemVO.VOLUME_SMOOTHED);
        row.setSourceDate(date.minusDays(1));
        row.setCandidateCount(2);
        return row;
    }

    private static List<DailyProblemRow> candidates() {
        DailyProblemRow first = new DailyProblemRow();
        first.setId(1L);
        first.setTitle("题目一");
        first.setDifficulty(1);
        first.setType("PROGRAMMING");
        DailyProblemRow second = new DailyProblemRow();
        second.setId(2L);
        second.setTitle("题目二");
        second.setDifficulty(2);
        second.setType("PROGRAMMING");
        return List.of(first, second);
    }
}

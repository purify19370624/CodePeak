package com.codeleap.activity;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import com.codeleap.common.BizException;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActivityCalendarServiceTests {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T04:00:00Z"), ZONE);

    @Test
    void returnsCurrentYearAndEveryYearSinceRegistration() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ActivityArchiveMapper mapper = mock(ActivityArchiveMapper.class);
        LocalDate end = LocalDate.of(2026, 12, 19);
        LocalDate start = LocalDate.of(2026, 1, 1);
        when(mapper.selectUserRegistrationYear(7L)).thenReturn(2025);
        when(mapper.selectDailyRange(7L, start, end)).thenReturn(List.of(
            row("2026-12-15", 1),
            row("2026-12-17", 2),
            row("2026-12-18", 3),
            row("2026-12-19", 1)));

        ActivityCalendarService service = new ActivityCalendarService(
            redis, mapper, CLOCK, false, "hash", 24);
        ActivityHeatmapVO heatmap = service.heatmap(7L);

        assertThat(heatmap.days()).hasSize(353);
        assertThat(heatmap.startDate()).isEqualTo(start);
        assertThat(heatmap.endDate()).isEqualTo(end);
        assertThat(heatmap.year()).isEqualTo(2026);
        assertThat(heatmap.availableYears()).containsExactly(2026, 2025);
        assertThat(heatmap.days().get(0).date()).isEqualTo(start);
        assertThat(heatmap.days().get(352).date()).isEqualTo(end);
        assertThat(heatmap.totalSubmissions()).isEqualTo(7);
        assertThat(heatmap.activeDays()).isEqualTo(4);
        assertThat(heatmap.currentStreak()).isEqualTo(3);
        assertThat(heatmap.longestStreak()).isEqualTo(3);
        assertThat(heatmap.maxDailyCount()).isEqualTo(3);
        verify(mapper).selectDailyRange(eq(7L), any(LocalDate.class), any(LocalDate.class));
    }

    @Test
    void keepsYesterdayStreakAliveUntilTodayHasEnded() {
        LocalDate end = LocalDate.of(2026, 12, 19);
        LocalDate start = end.minusDays(364);
        ActivityHeatmapVO heatmap = ActivityCalendarService.summarize(start, end, Map.of(
            LocalDate.of(2026, 12, 17), 2,
            LocalDate.of(2026, 12, 18), 1));

        assertThat(heatmap.currentStreak()).isEqualTo(2);
        assertThat(heatmap.longestStreak()).isEqualTo(2);
    }

    @Test
    void includesYearsAfterRegistrationEvenWithoutSubmissions() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ActivityArchiveMapper mapper = mock(ActivityArchiveMapper.class);
        LocalDate start = LocalDate.of(2025, 1, 1);
        LocalDate end = LocalDate.of(2025, 12, 31);
        when(mapper.selectUserRegistrationYear(9L)).thenReturn(2025);
        when(mapper.selectDailyRange(9L, start, end)).thenReturn(List.of());
        when(mapper.selectSubmissionDailyRange(9L, start, end.plusDays(1))).thenReturn(List.of());

        ActivityCalendarService service = new ActivityCalendarService(
            redis, mapper, CLOCK, false, "hash", 24);
        ActivityHeatmapVO heatmap = service.heatmap(9L, 2025);

        assertThat(heatmap.days()).hasSize(365);
        assertThat(heatmap.startDate()).isEqualTo(start);
        assertThat(heatmap.endDate()).isEqualTo(end);
        assertThat(heatmap.year()).isEqualTo(2025);
        assertThat(heatmap.availableYears()).containsExactly(2026, 2025);
        assertThat(heatmap.totalSubmissions()).isZero();
    }

    @Test
    void fallsBackToExistingSubmissionsBeforeArchiveTablesAreInstalled() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ActivityArchiveMapper mapper = mock(ActivityArchiveMapper.class);
        LocalDate end = LocalDate.of(2026, 12, 19);
        LocalDate start = LocalDate.of(2026, 1, 1);
        when(mapper.selectUserRegistrationYear(8L)).thenReturn(2026);
        when(mapper.selectDailyRange(8L, start, end))
            .thenThrow(new DataAccessResourceFailureException("user_activity_daily does not exist"));
        when(mapper.selectSubmissionDailyRange(8L, start, end.plusDays(1)))
            .thenReturn(List.of(row("2026-12-19", 4)));

        ActivityCalendarService service = new ActivityCalendarService(
            redis, mapper, CLOCK, false, "hash", 24);
        ActivityHeatmapVO heatmap = service.heatmap(8L);

        assertThat(heatmap.totalSubmissions()).isEqualTo(4);
        assertThat(heatmap.days()).hasSize(353);
        assertThat(heatmap.availableYears()).containsExactly(2026);
        verify(mapper).selectSubmissionDailyRange(8L, start, end.plusDays(1));
    }

    @Test
    void rejectsYearBeforeRegistration() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ActivityArchiveMapper mapper = mock(ActivityArchiveMapper.class);
        when(mapper.selectUserRegistrationYear(11L)).thenReturn(2025);

        ActivityCalendarService service = new ActivityCalendarService(
            redis, mapper, CLOCK, false, "hash", 24);

        assertThatThrownBy(() -> service.heatmap(11L, 2024))
            .isInstanceOf(BizException.class)
            .hasMessage("只能查看注册年份及之后的统计");
    }

    @Test
    void loadsHistoricalSubmissionsWhenArchiveYearIsEmpty() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ActivityArchiveMapper mapper = mock(ActivityArchiveMapper.class);
        LocalDate start = LocalDate.of(2025, 1, 1);
        LocalDate end = LocalDate.of(2025, 12, 31);
        when(mapper.selectUserRegistrationYear(12L)).thenReturn(2025);
        when(mapper.selectDailyRange(12L, start, end)).thenReturn(List.of());
        when(mapper.selectSubmissionDailyRange(12L, start, end.plusDays(1)))
            .thenReturn(List.of(row("2025-06-01", 3)));

        ActivityCalendarService service = new ActivityCalendarService(
            redis, mapper, CLOCK, false, "hash", 24);
        ActivityHeatmapVO heatmap = service.heatmap(12L, 2025);

        assertThat(heatmap.year()).isEqualTo(2025);
        assertThat(heatmap.availableYears()).containsExactly(2026, 2025);
        assertThat(heatmap.totalSubmissions()).isEqualTo(3);
        assertThat(heatmap.days()).hasSize(365);
        verify(mapper).selectSubmissionDailyRange(12L, start, end.plusDays(1));
    }

    @Test
    void monthlyKeysKeepHashAndBitmapNamespacesSeparate() {
        assertThat(ActivityRecordingService.activityKey(false, 42L, java.time.YearMonth.of(2026, 3)))
            .isEqualTo("codeleap:activity:hash:42:202603");
        assertThat(ActivityRecordingService.activityKey(true, 42L, java.time.YearMonth.of(2026, 3)))
            .isEqualTo("codeleap:activity:bitmap:42:202603");
    }

    private static ActivityDailyRow row(String date, int count) {
        ActivityDailyRow row = new ActivityDailyRow();
        row.setActivityDate(LocalDate.parse(date));
        row.setActivityCount(count);
        return row;
    }
}

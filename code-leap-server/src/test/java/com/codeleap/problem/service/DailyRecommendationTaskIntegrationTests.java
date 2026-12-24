package com.codeleap.problem.service;

import java.time.LocalDate;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyRecommendationConfigRow;
import com.codeleap.problem.dto.DailyRecommendationPlan;
import com.codeleap.problem.mapper.DailyRecommendationMapper;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DailyRecommendationTaskIntegrationTests {

    @Autowired
    private DailyRecommendationTaskService taskService;

    @Autowired
    private DailyRecommendationMapper mapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void rebuildIsIdempotentAcrossDailyStatsAndConfigUpserts() {
        LocalDate configDate = LocalDate.of(2031, 2, 10);
        LocalDate statDate = configDate.minusDays(1);
        long problem1 = 8_810_001L;
        long problem2 = 8_810_002L;
        long version1 = 8_820_001L;
        long version2 = 8_820_002L;
        insertProblem(problem1, version1, "聚合题一");
        insertProblem(problem2, version2, "聚合题二");
        insertSubmission(problem1, version1, 8_830_001L, statDate);
        insertSubmission(problem1, version1, 8_830_002L, statDate);
        insertSubmission(problem2, version2, 8_830_003L, statDate);

        DailyRecommendationPlan first = taskService.rebuild(configDate);
        DailyRecommendationPlan second = taskService.rebuild(configDate);

        assertThat(first.config().yesterdaySubmissions()).isEqualTo(3);
        assertThat(second.config().yesterdaySubmissions()).isEqualTo(3);
        Long totalSubmissions = jdbc.queryForObject(
            "SELECT SUM(submission_count) FROM daily_stats WHERE stat_date = ?", Long.class, statDate);
        Integer configRows = jdbc.queryForObject(
            "SELECT COUNT(*) FROM daily_recommend_config WHERE config_date = ?", Integer.class, configDate);
        DailyRecommendationConfigRow stored = mapper.selectConfigByDate(configDate);
        List<DailyProblemRow> candidates = mapper.selectPublishedProblems();

        assertThat(totalSubmissions).isEqualTo(3);
        assertThat(configRows).isEqualTo(1);
        assertThat(stored.getYesterdaySubmissions()).isEqualTo(3);
        assertThat(stored.getAlgorithmMode()).isEqualTo("YESTERDAY_TOP");
        assertThat(first.candidates()).extracting(DailyProblemRow::getId).startsWith(problem1);
        assertThat(candidates).extracting(DailyProblemRow::getId).contains(problem1, problem2);
    }

    private void insertProblem(long problemId, long versionId, String title) {
        jdbc.update("""
            INSERT INTO problem
                (id, title, difficulty, problem_type, time_limit_ms, memory_limit_mb, published_version_id, deleted)
            VALUES (?, ?, 2, 'PROGRAMMING', 1000, 256, ?, 0)
            """, problemId, title, versionId);
        jdbc.update("""
            INSERT INTO problem_version
                (id, problem_id, version_no, status, title, difficulty, problem_type,
                 time_limit_ms, memory_limit_mb, reference_answer, validation_status, published_at)
            VALUES (?, ?, 1, 'PUBLISHED', ?, 2, 'PROGRAMMING', 1000, 256, 'reference', 'PASSED', CURRENT_TIMESTAMP)
            """, versionId, problemId, title);
    }

    private void insertSubmission(long problemId, long versionId, long userId, LocalDate date) {
        jdbc.update("""
            INSERT INTO judge_submission
                (user_id, problem_id, problem_version_id, language, code, status, create_time)
            VALUES (?, ?, ?, 'cpp', 'code', 'AC', ?)
            """, userId, problemId, versionId, date.atTime(12, 0));
    }
}

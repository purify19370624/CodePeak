package com.codeleap.recommendation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class PersonalizedRecommendationFlowTests {
    private static final long USER_ID = 101L;

    @Autowired PersonalizedRecommendationService recommendationService;
    @Autowired RecommendationMapper recommendationMapper;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM ai_diagnosis_knowledge_tag");
        jdbc.update("DELETE FROM ai_diagnosis_result");
        jdbc.update("DELETE FROM judge_submission");
        jdbc.update("DELETE FROM problem_tag");
        jdbc.update("DELETE FROM knowledge_tag");
        jdbc.update("DELETE FROM problem");
    }

    @Test
    void ranksEligibleCandidatesFromSqlFactsAndRecalculatesAfterAnAcceptedPractice() {
        long binarySearch = tag("二分查找");
        long arrays = tag("数组");
        long graph = tag("图论");
        LocalDateTime now = LocalDateTime.now();

        long binaryAccepted = historyProblem("二分已通过样例", 2);
        long binaryWrongOne = historyProblem("二分错误样例一", 2);
        long binaryWrongTwo = historyProblem("二分错误样例二", 2);
        relate(binaryAccepted, binarySearch);
        relate(binaryWrongOne, binarySearch);
        relate(binaryWrongTwo, binarySearch);
        submission(binaryAccepted, "AC", now.minusDays(40));
        long wrongOne = submission(binaryWrongOne, "WA", now.minusDays(41));
        long wrongTwo = submission(binaryWrongTwo, "WA", now.minusDays(42));
        aiDiagnosis(81002L, 91002L, wrongOne, "BOUNDARY_ERROR", "二分查找");
        // AI 保存的是名称快照，可能带首尾空格；不能依赖两张表的数据库排序规则相同。
        aiDiagnosis(81003L, 91003L, wrongTwo, "BOUNDARY_ERROR", " 二分查找 ");

        // 数组共练过四题：三题近期简单题通过，一题较早失败，因此通过率 75%，不会压过二分查找。
        for (int index = 0; index < 3; index++) {
            long recent = historyProblem("近期数组练习" + index, 1);
            relate(recent, arrays);
            submission(recent, "AC", now.minusDays(index + 1L));
        }
        long oldArrayFailure = historyProblem("较早数组失败", 1);
        relate(oldArrayFailure, arrays);
        submission(oldArrayFailure, "WA", now.minusDays(35));

        long passedCandidate = candidate("已经通过的二分题", 2, binarySearch, "PROGRAMMING", true, false);
        submission(passedCandidate, "AC", now.minusDays(45));
        candidate("未发布二分题", 2, binarySearch, "PROGRAMMING", false, false);
        candidate("已删除二分题", 2, binarySearch, "PROGRAMMING", true, true);
        candidate("图论进阶题", 2, graph, "PROGRAMMING", true, false);

        long hard = candidate("二分查找·进阶", 3, binarySearch, "PROGRAMMING", true, false);
        long firstEasy = candidate("二分查找·简单一", 1, binarySearch, "PROGRAMMING", true, false);
        long secondEasy = candidate("二分查找·简单二", 1, binarySearch, "PROGRAMMING", true, false);
        long thirdEasy = candidate("二分查找·简单三", 1, binarySearch, "PROGRAMMING", true, false);
        long firstMedium = candidate("二分查找·下界", 2, binarySearch, "PROGRAMMING", true, false);
        long secondMedium = candidate("二分查找·上界", 2, binarySearch, "PROGRAMMING", true, false);
        long thirdMedium = candidate("二分查找·旋转数组", 2, binarySearch, "PROGRAMMING", true, false);
        long fourthMedium = candidate("二分答案", 2, binarySearch, "PROGRAMMING", true, false);
        long fifthMedium = candidate("二分查找·峰值", 2, binarySearch, "PROGRAMMING", true, false);
        long excludedSixth = candidate("二分查找·第六道", 2, binarySearch, "PROGRAMMING", true, false);

        List<RecentAiErrorRow> recentAiErrors = recommendationMapper.selectRecentAiErrors(
            USER_ID, now.minusDays(30), now.plusMinutes(1));
        assertEquals(2, recentAiErrors.size(), recentAiErrors.toString());
        RecommendationResultVO first = recommendationService.recommend(USER_ID);

        assertEquals("KNOWLEDGE_AND_DIFFICULTY", first.scoringMode());
        assertEquals(0.50, first.configuredWeights().knowledgePoint());
        assertEquals(0.30, first.configuredWeights().difficulty());
        assertEquals(0.20, first.configuredWeights().errorType());
        assertEquals(0.625, first.effectiveWeights().knowledgePoint());
        assertEquals(0.375, first.effectiveWeights().difficulty());
        assertEquals(0.0, first.effectiveWeights().errorType());
        assertEquals(2, first.difficultyProfile().targetDifficulty());
        assertEquals(3, first.difficultyProfile().recentSubmissionCount());
        assertEquals(100.0, first.difficultyProfile().recentWeightedPassRate());

        FocusPointVO focus = first.focusPoints().get(0);
        assertEquals(binarySearch, focus.tagId());
        assertEquals(50.0, focus.passRate());
        assertEquals(4, focus.practicedProblems());
        assertEquals(2, focus.passedProblems());
        assertEquals(2, focus.recentAiDiagnoses());
        assertEquals("BOUNDARY_ERROR", focus.dominantErrorType());
        assertEquals("边界错误", focus.dominantErrorTypeLabel());

        assertEquals(5, first.recommendations().size());
        assertEquals(List.of(firstEasy, secondEasy, firstMedium, secondMedium, hard),
            first.recommendations().stream().map(RecommendedProblemVO::problemId).toList());
        assertTrue(first.recommendations().stream().noneMatch(item -> item.problemId().equals(excludedSixth)
            || item.problemId().equals(thirdEasy) || item.problemId().equals(passedCandidate)));
        assertEquals(List.of(1, 1, 2, 2, 3), first.recommendations().stream()
            .map(RecommendedProblemVO::difficulty).toList());
        assertTrue(first.recommendations().stream().allMatch(item -> item.recommendationScore() < 100.0));
        assertEquals(60.0, first.recommendations().get(0).recommendationScore());
        RecommendedProblemVO targetProblem = first.recommendations().get(2);
        assertEquals(73.1, targetProblem.recommendationScore());
        assertEquals(60.0, targetProblem.knowledgeMatchScore());
        assertEquals(95.0, targetProblem.difficultyMatchScore());
        assertNull(targetProblem.errorTypeMatchScore());
        assertEquals(List.of("二分查找"), targetProblem.matchedKnowledgePoints());
        assertTrue(targetProblem.reason().contains("通过率为 50.0%（2/4）"));
        assertTrue(targetProblem.reason().contains("2 次 AI 归因"));
        assertTrue(targetProblem.reason().contains("边界错误"));
        assertTrue(targetProblem.reason().contains("建议的中等难度一致"));

        // 正常判题写入 AC 后再次打开推荐：题目消失，学情统计与下一轮排序实时变化。
        submission(firstMedium, "AC", LocalDateTime.now().minusSeconds(1));
        RecommendationResultVO refreshed = recommendationService.recommend(USER_ID);

        assertFalse(refreshed.recommendations().stream().anyMatch(item -> item.problemId().equals(firstMedium)));
        FocusPointVO binaryAfterPractice = refreshed.focusPoints().stream()
            .filter(item -> item.tagId() == binarySearch).findFirst().orElseThrow();
        assertEquals(60.0, binaryAfterPractice.passRate());
        assertEquals(5, binaryAfterPractice.practicedProblems());
        assertEquals(3, binaryAfterPractice.passedProblems());
        assertEquals(4, refreshed.difficultyProfile().recentSubmissionCount());
        assertEquals(5, refreshed.recommendations().size());
    }

    @Test
    void givesPublishedStarterProblemsWhenTheUserHasNoLearningFacts() {
        long tag = tag("模拟");
        long easy = candidate("入门模拟题", 1, tag, "PROGRAMMING", true, false);
        long medium = candidate("中等模拟题", 2, tag, "PROGRAMMING", true, false);
        candidate("未发布模拟题", 1, tag, "PROGRAMMING", false, false);

        RecommendationResultVO result = recommendationService.recommend(USER_ID);

        assertEquals("DIFFICULTY_ONLY", result.scoringMode());
        assertEquals(1.0, result.effectiveWeights().difficulty());
        assertEquals(1, result.difficultyProfile().targetDifficulty());
        assertTrue(result.focusPoints().isEmpty());
        assertEquals(List.of(easy, medium), result.recommendations().stream().map(RecommendedProblemVO::problemId).toList());
        assertEquals(95.0, result.recommendations().get(0).recommendationScore());
        assertEquals(60.0, result.recommendations().get(1).recommendationScore());
        assertTrue(result.recommendations().get(0).reason().contains("简单难度"));
        assertTrue(result.recommendations().get(1).reason().contains("在简单题之后逐步挑战"));
    }

    private long tag(String name) {
        jdbc.update("INSERT INTO knowledge_tag (name) VALUES (?)", name);
        return jdbc.queryForObject("SELECT id FROM knowledge_tag WHERE name = ?", Long.class, name);
    }

    private long historyProblem(String title, int difficulty) {
        jdbc.update("""
            INSERT INTO problem (title, difficulty, problem_type, published_version_id)
            VALUES (?, ?, 'PROGRAMMING', NULL)
            """, title, difficulty);
        return jdbc.queryForObject("SELECT id FROM problem WHERE title = ?", Long.class, title);
    }

    private long candidate(String title, int difficulty, long tagId, String type, boolean published, boolean deleted) {
        jdbc.update("""
            INSERT INTO problem (title, difficulty, problem_type, published_version_id, deleted)
            VALUES (?, ?, ?, ?, ?)
            """, title, difficulty, type, published ? 1L : null, deleted ? 1 : 0);
        long id = jdbc.queryForObject("SELECT id FROM problem WHERE title = ?", Long.class, title);
        jdbc.update("UPDATE problem SET problem_no = ? WHERE id = ?", id, id);
        relate(id, tagId);
        return id;
    }

    private void relate(long problemId, long tagId) {
        jdbc.update("INSERT INTO problem_tag (problem_id, tag_id) VALUES (?, ?)", problemId, tagId);
    }

    private long submission(long problemId, String status, LocalDateTime createTime) {
        jdbc.update("""
            INSERT INTO judge_submission (user_id, problem_id, language, code, status, create_time)
            VALUES (?, ?, 'cpp', 'code', ?, ?)
            """, USER_ID, problemId, status, Timestamp.valueOf(createTime));
        return jdbc.queryForObject("""
            SELECT id FROM judge_submission WHERE user_id = ? AND problem_id = ? ORDER BY id DESC LIMIT 1
            """, Long.class, USER_ID, problemId);
    }

    private void aiDiagnosis(long resultId, long taskId, long submissionId, String category, String tagName) {
        jdbc.update("""
            INSERT INTO ai_diagnosis_result
                (id, task_id, submission_id, user_id, primary_category, evidence_sufficiency, result_json,
                 prompt_version, model_name, schema_version, create_time)
            VALUES (?, ?, ?, ?, ?, 'SUFFICIENT', '{}', 'test', 'test-model', 'result-v2', ?)
            """, resultId, taskId, submissionId, USER_ID, category,
            Timestamp.valueOf(LocalDateTime.now().minusMinutes(1)));
        jdbc.update("INSERT INTO ai_diagnosis_knowledge_tag (result_id, tag_name) VALUES (?, ?)", resultId, tagName);
    }
}

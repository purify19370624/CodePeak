package com.codeleap.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
class LearningAnalyticsFlowTests {
    @Autowired LearningAnalyticsService analyticsService;
    @Autowired LearningRecommendationService recommendationService;
    @Autowired LearningAiAnalysisService aiAnalysisService;
    @Autowired LearningAiAnalysisRecordMapper aiAnalysisRecordMapper;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM learning_ai_analysis");
        jdbc.update("DELETE FROM judge_submission");
        jdbc.update("DELETE FROM problem_tag");
        jdbc.update("DELETE FROM knowledge_tag");
        jdbc.update("DELETE FROM problem");
    }

    @Test
    void aggregatesDistinctProblemsAndBuildsWeaknessRecommendations() {
        long arrays = tag("数组");
        long dp = tag("动态规划");
        long linked = tag("链表");
        long p1 = problem("两数之和", 1, true);
        long p2 = problem("区间查询", 2, true);
        long p3 = problem("环形链表", 3, true);
        long p6 = problem("已通过数组题", 2, true);
        long p7 = problem("链表反转", 2, true);
        long p8 = problem("链表合并", 2, true);
        relation(p1, arrays);
        relation(p1, dp);
        relation(p2, arrays);
        relation(p2, linked);
        relation(p3, arrays);
        relation(p3, linked);
        relation(p7, linked);
        relation(p8, linked);

        LocalDateTime now = LocalDateTime.now();
        submission(1, p1, "WA", now.minusDays(2));
        submission(1, p1, "AC", now.minusDays(1));
        submission(1, p2, "AC", now.minusDays(1).plusHours(1));
        submission(1, p2, "WA", now);
        submission(1, p3, "WA", now.plusMinutes(1));
        submission(1, p8, "WA", now.plusMinutes(2));
        submission(1, p6, "AC", now.minusDays(8));

        LearningAnalyticsVO analytics = analyticsService.overview(1, 14);

        assertEquals(5, analytics.summary().practicedProblems());
        assertEquals(3, analytics.summary().passedProblems());
        assertEquals(7, analytics.summary().totalSubmissions());
        assertEquals(3, analytics.summary().acceptedSubmissions());
        assertEquals(60.0, analytics.summary().problemPassRate());
        assertEquals(42.9, analytics.summary().submissionPassRate());
        assertEquals(40.0, analytics.summary().firstSubmissionPassRate());
        assertEquals(1, analytics.knowledgePoints().stream()
            .filter(point -> MasteryLevel.WEAK.name().equals(point.masteryLevel())).count());

        LearningAnalyticsVO.KnowledgePoint array = point(analytics, "数组");
        assertEquals(3, array.practicedProblems());
        assertEquals(2, array.passedProblems());
        assertEquals(1, array.firstSubmissionPassed());
        assertEquals(56.7, array.masteryScore());
        assertEquals(MasteryLevel.NEEDS_IMPROVEMENT.name(), array.masteryLevel());
        assertFalse(array.insufficientSample());

        LearningAnalyticsVO.KnowledgePoint dynamic = point(analytics, "动态规划");
        assertEquals(1, dynamic.practicedProblems());
        assertEquals(MasteryLevel.INSUFFICIENT.name(), dynamic.masteryLevel());
        assertTrue(dynamic.insufficientSample());

        LearningAnalyticsVO.KnowledgePoint linkedPoint = point(analytics, "链表");
        assertEquals(33.3, linkedPoint.masteryScore());
        assertEquals(MasteryLevel.WEAK.name(), linkedPoint.masteryLevel());
        assertFalse(linkedPoint.insufficientSample());

        assertEquals(4, analytics.errorDistribution().stream()
            .filter(item -> "WA".equals(item.status())).findFirst().orElseThrow().count());
        assertEquals(14, analytics.practiceTrend().size());
        LearningAnalyticsVO.TrendPoint lastDay = analytics.practiceTrend().get(13);
        assertEquals(now.toLocalDate(), lastDay.date());
        assertEquals(3, lastDay.submissions());
        assertEquals(0, lastDay.accepted());

        var recommendations = recommendationService.recommendations(1);
        assertEquals(3, recommendations.size());
        assertEquals(p7, recommendations.get(0).problemId());
        assertEquals(p7, recommendations.get(0).problemNo().longValue());
        assertEquals("链表", recommendations.get(0).matchedKnowledgePoints().get(0));
    }

    @Test
    void storesAndRestoresAiLearningAnalysisForItsOwner() throws Exception {
        LearningAiAdviceVO generated = new LearningAiAdviceVO(null, "保存的学习建议",
            List.of(new LearningAiAdviceVO.Priority("处理链表边界错误", "链表通过率偏低", "复盘边界用例")),
            List.of(new LearningAiAdviceVO.KnowledgeFocus("链表", "通过率偏低", "完成链表反转")),
            List.of("完成链表反转"),
            "kimi-k3", LocalDateTime.now());
        LearningAiAnalysisRecord record = new LearningAiAnalysisRecord();
        record.setUserId(9L);
        record.setAnalyticsSnapshotJson("{\"summary\":{\"practicedProblems\":3}}");
        record.setAnalysisJson(new tools.jackson.databind.ObjectMapper().writeValueAsString(generated));
        record.setModelName("kimi-k3");
        record.setCreateTime(LocalDateTime.now());

        aiAnalysisRecordMapper.insertSelective(record);

        assertNotNull(record.getId());
        List<LearningAiAdviceVO> history = aiAnalysisService.history(9L);
        assertEquals(1, history.size());
        assertEquals(record.getId(), history.get(0).id());
        assertEquals("保存的学习建议", history.get(0).summary());
        assertTrue(aiAnalysisService.history(10L).isEmpty());
    }

    @Test
    void deletesOnlyAiLearningAnalysesOwnedByTheCurrentUser() throws Exception {
        LearningAiAnalysisRecord older = analysisRecord(9L, "较早的分析", LocalDateTime.now().minusMinutes(2));
        LearningAiAnalysisRecord latest = analysisRecord(9L, "最新的分析", LocalDateTime.now().minusMinutes(1));
        LearningAiAnalysisRecord anotherUsers = analysisRecord(10L, "其他用户的分析", LocalDateTime.now());
        aiAnalysisRecordMapper.insertSelective(older);
        aiAnalysisRecordMapper.insertSelective(latest);
        aiAnalysisRecordMapper.insertSelective(anotherUsers);

        assertFalse(aiAnalysisService.delete(9L, anotherUsers.getId()));
        assertTrue(aiAnalysisService.history(10L).stream().anyMatch(item -> item.id().equals(anotherUsers.getId())));

        assertTrue(aiAnalysisService.delete(9L, older.getId()));
        assertEquals(List.of(latest.getId()), aiAnalysisService.history(9L).stream().map(LearningAiAdviceVO::id).toList());
        assertFalse(aiAnalysisService.delete(9L, older.getId()));
        assertTrue(aiAnalysisService.history(10L).stream().anyMatch(item -> item.id().equals(anotherUsers.getId())));
    }

    private LearningAiAnalysisRecord analysisRecord(long userId, String summary, LocalDateTime generatedAt) throws Exception {
        LearningAiAdviceVO generated = new LearningAiAdviceVO(null, summary,
            List.of(new LearningAiAdviceVO.Priority("处理链表边界错误", "链表通过率偏低", "复盘边界用例")),
            List.of(), List.of("完成链表反转"),
            "kimi-k3", generatedAt);
        LearningAiAnalysisRecord record = new LearningAiAnalysisRecord();
        record.setUserId(userId);
        record.setAnalyticsSnapshotJson("{\"summary\":{\"practicedProblems\":3}}");
        record.setAnalysisJson(new tools.jackson.databind.ObjectMapper().writeValueAsString(generated));
        record.setModelName("kimi-k3");
        record.setCreateTime(generatedAt);
        return record;
    }

    private LearningAnalyticsVO.KnowledgePoint point(LearningAnalyticsVO analytics, String name) {
        return analytics.knowledgePoints().stream().filter(item -> name.equals(item.tagName()))
            .findFirst().orElseThrow();
    }

    private long tag(String name) {
        jdbc.update("INSERT INTO knowledge_tag (name) VALUES (?)", name);
        return jdbc.queryForObject("SELECT id FROM knowledge_tag WHERE name = ?", Long.class, name);
    }

    private long problem(String title, int difficulty, boolean published) {
        jdbc.update("""
            INSERT INTO problem (title, difficulty, problem_type, published_version_id)
            VALUES (?, ?, 'PROGRAMMING', ?)
            """, title, difficulty, published ? 1L : null);
        long id = jdbc.queryForObject("SELECT id FROM problem WHERE title = ?", Long.class, title);
        jdbc.update("UPDATE problem SET problem_no = ? WHERE id = ?", id, id);
        return id;
    }

    private void relation(long problemId, long tagId) {
        jdbc.update("INSERT INTO problem_tag (problem_id, tag_id) VALUES (?, ?)", problemId, tagId);
    }

    private void submission(long userId, long problemId, String status, LocalDateTime createTime) {
        jdbc.update("""
            INSERT INTO judge_submission (user_id, problem_id, language, code, status, create_time)
            VALUES (?, ?, 'cpp', 'code', ?, ?)
            """, userId, problemId, status, Timestamp.valueOf(createTime));
    }
}

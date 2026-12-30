package com.codeleap.recommendation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
class RecommendationRefreshFlowTests {
    private static final long USER_ID = 202L;

    @Autowired RecommendationQueryService queryService;
    @Autowired RecommendationRefreshService refreshService;
    @Autowired RecommendationChangeMarker changeMarker;
    @Autowired RecommendationStateMapper stateMapper;
    @Autowired RecommendationSnapshotMapper snapshotMapper;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM recommendation_refresh_task");
        jdbc.update("DELETE FROM user_recommendation_snapshot");
        jdbc.update("DELETE FROM ai_diagnosis_knowledge_tag");
        jdbc.update("DELETE FROM ai_diagnosis_result");
        jdbc.update("DELETE FROM judge_submission");
        jdbc.update("DELETE FROM problem_tag");
        jdbc.update("DELETE FROM knowledge_tag");
        jdbc.update("DELETE FROM problem");
    }

    @Test
    void pageReadsSnapshotsWhileScheduledBatchPersistsMysqlBeforePublishing() {
        seedLearningFacts();

        RecommendationViewVO initial = queryService.get(USER_ID);
        assertEquals(RecommendationViewVO.PENDING, initial.status());
        assertNull(initial.recommendation());
        RecommendationRefreshTaskRow queued = task(USER_ID);
        assertEquals(1L, queued.getChangeVersion());

        // 等待期间前端可以轮询或重复刷新；只登记一次，不会反复递增版本号或执行算法。
        queryService.get(USER_ID);
        assertEquals(1L, task(USER_ID).getChangeVersion());
        assertNull(snapshotMapper.findByUserId(USER_ID));

        changeMarker.markChanged(USER_ID);
        changeMarker.markChanged(USER_ID);
        assertEquals(3L, task(USER_ID).getChangeVersion());
        RecommendationRefreshService.RefreshResult firstBatch = refreshService.refreshPending();
        assertEquals(1, firstBatch.refreshed());
        assertEquals(0, firstBatch.failed());
        assertNull(task(USER_ID));

        RecommendationSnapshotRow firstSnapshot = snapshotMapper.findByUserId(USER_ID);
        assertNotNull(firstSnapshot);
        assertEquals(3L, firstSnapshot.getChangeVersion());
        RecommendationViewVO ready = queryService.get(USER_ID);
        assertEquals(RecommendationViewVO.READY, ready.status());
        assertEquals(RecommendationResultVO.CURRENT_ALGORITHM_VERSION,
            ready.recommendation().algorithmVersion());
        assertEquals(List.of("待完成题", "下一题"), ready.recommendation().recommendations().stream()
            .map(RecommendedProblemVO::title).toList());

        // 正常判题会在保存提交的同一事务里标记变化；页面在下一次任务前继续直接读旧快照。
        insertion(problemId("待完成题"), "AC", LocalDateTime.now());
        changeMarker.markChanged(USER_ID);
        assertEquals(1L, task(USER_ID).getChangeVersion());
        RecommendationViewVO stale = queryService.get(USER_ID);
        assertEquals(RecommendationViewVO.READY, stale.status());
        assertTrue(stale.recommendation().recommendations().stream()
            .anyMatch(item -> "待完成题".equals(item.title())));

        RecommendationRefreshService.RefreshResult secondBatch = refreshService.refreshPending();
        assertEquals(1, secondBatch.refreshed());
        RecommendationViewVO refreshed = queryService.get(USER_ID);
        assertEquals(List.of("下一题"), refreshed.recommendation().recommendations().stream()
            .map(RecommendedProblemVO::title).toList());
        assertEquals(1L, snapshotMapper.findByUserId(USER_ID).getChangeVersion());
        assertFalse(refreshed.recommendation().recommendations().stream()
            .anyMatch(item -> "待完成题".equals(item.title())));
    }

    @Test
    void legacySnapshotWithoutAlgorithmVersionQueuesARepairInsteadOfBeingServed() {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("""
            INSERT INTO user_recommendation_snapshot
                (user_id, payload_json, change_version, computed_at, updated_at)
            VALUES (?, '{}', 1, ?, ?)
            """, USER_ID, Timestamp.valueOf(now), Timestamp.valueOf(now));

        RecommendationViewVO view = queryService.get(USER_ID);

        assertEquals(RecommendationViewVO.PENDING, view.status());
        assertNull(view.recommendation());
        assertEquals(1L, task(USER_ID).getChangeVersion());
    }

    @Test
    void changeArrivingDuringProcessingRemainsPendingAfterOldVersionFinishes() {
        seedLearningFacts();
        changeMarker.markChanged(USER_ID);
        LocalDateTime now = LocalDateTime.now();
        RecommendationRefreshTaskRow candidate = stateMapper.selectClaimCandidate(now);
        assertEquals(1L, candidate.getChangeVersion());
        assertEquals(1, stateMapper.claim(USER_ID, 1L, "old-worker", now.plusMinutes(15), now));

        changeMarker.markChanged(USER_ID);
        RecommendationRefreshTaskRow advanced = task(USER_ID);
        assertEquals(2L, advanced.getChangeVersion());
        assertEquals("old-worker", advanced.getLeaseOwner());

        assertEquals(0, stateMapper.acknowledge(USER_ID, 1L, "old-worker"));
        stateMapper.releaseLease(USER_ID, "old-worker");
        assertEquals(2L, task(USER_ID).getChangeVersion());
        assertEquals(1, refreshService.refreshPending().refreshed());
        assertEquals(2L, snapshotMapper.findByUserId(USER_ID).getChangeVersion());
        assertNull(task(USER_ID));
    }

    private long historyProblemId;

    private void seedLearningFacts() {
        jdbc.update("INSERT INTO knowledge_tag (name) VALUES ('模拟')");
        long tagId = jdbc.queryForObject("SELECT id FROM knowledge_tag WHERE name = '模拟'", Long.class);

        jdbc.update("""
            INSERT INTO problem (title, difficulty, problem_type, published_version_id)
            VALUES ('历史错题', 1, 'PROGRAMMING', NULL)
            """);
        historyProblemId = jdbc.queryForObject("SELECT id FROM problem WHERE title = '历史错题'", Long.class);
        jdbc.update("INSERT INTO problem_tag (problem_id, tag_id) VALUES (?, ?)", historyProblemId, tagId);
        insertion(historyProblemId, "WA", LocalDateTime.now().minusHours(2));

        starter("待完成题", 1, tagId);
        starter("下一题", 1, tagId);
    }

    private void starter(String title, int difficulty, long tagId) {
        jdbc.update("""
            INSERT INTO problem (title, difficulty, problem_type, published_version_id)
            VALUES (?, ?, 'PROGRAMMING', 1)
            """, title, difficulty);
        long problemId = jdbc.queryForObject("SELECT id FROM problem WHERE title = ?", Long.class, title);
        jdbc.update("UPDATE problem SET problem_no = ? WHERE id = ?", problemId, problemId);
        jdbc.update("INSERT INTO problem_tag (problem_id, tag_id) VALUES (?, ?)", problemId, tagId);
    }

    private void insertion(long problemId, String status, LocalDateTime createTime) {
        jdbc.update("""
            INSERT INTO judge_submission (user_id, problem_id, language, code, status, create_time)
            VALUES (?, ?, 'cpp', 'code', ?, ?)
            """, USER_ID, problemId, status, Timestamp.valueOf(createTime));
    }

    private long problemId(String title) {
        return jdbc.queryForObject("SELECT id FROM problem WHERE title = ?", Long.class, title);
    }

    private RecommendationRefreshTaskRow task(long userId) {
        return jdbc.query("""
            SELECT user_id, change_version, first_changed_at, last_changed_at,
                   lease_owner, lease_until, attempt_count, last_error
              FROM recommendation_refresh_task WHERE user_id = ?
            """, rs -> {
                if (!rs.next()) return null;
                RecommendationRefreshTaskRow row = new RecommendationRefreshTaskRow();
                row.setUserId(rs.getLong("user_id"));
                row.setChangeVersion(rs.getLong("change_version"));
                row.setLeaseOwner(rs.getString("lease_owner"));
                row.setAttemptCount(rs.getInt("attempt_count"));
                return row;
            }, userId);
    }
}

package com.codeleap.diagnosis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.codeleap.common.BizException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class AiDiagnosisPersistenceTests {
    @Autowired AiDiagnosisTaskMapper mapper;
    @Autowired AiDiagnosisTriggerService triggers;
    @Autowired AiDiagnosisOutboxMapper outbox;
    @Autowired AiDiagnosisHistoryService historyService;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;
    @Autowired AiDiagnosisCompletionService completionService;
    @Autowired AiDiagnosisInsightService insightService;
    @Autowired AiDiagnosisQueryService queryService;

    @BeforeEach
    void clean() {
        jdbc.update("DELETE FROM recommendation_refresh_task");
        jdbc.update("DELETE FROM user_recommendation_snapshot");
        jdbc.update("DELETE FROM ai_diagnosis_knowledge_tag");
        jdbc.update("DELETE FROM ai_diagnosis_result");
        jdbc.update("DELETE FROM ai_diagnosis_task");
        jdbc.update("DELETE FROM ai_diagnosis_outbox");
        jdbc.update("DELETE FROM judge_submission");
    }

    @Test
    void uniqueSubmissionAndRollbackKeepTaskCreationSafe() {
        long failed = insertSubmission("WA");
        assertThrows(IllegalStateException.class, () -> transactions.executeWithoutResult(status -> {
            assertTrue(triggers.trigger(1L, failed).accepted());
            throw new IllegalStateException("rollback");
        }));
        assertNull(mapper.findBySubmissionId(failed));

        assertTrue(triggers.trigger(1L, failed).accepted());
        AiDiagnosisTask task = mapper.findBySubmissionId(failed);
        assertEquals("QUEUED", task.getStatus());
        assertFalse(triggers.trigger(1L, failed).accepted());
        assertEquals(1L, mapper.selectCountByQuery(com.mybatisflex.core.query.QueryWrapper.create()
            .eq(AiDiagnosisTask::getSubmissionId, failed)));
    }

    @Test
    void onlyOneConcurrentWorkerCanClaimAttemptAndOldAttemptCannotComplete() throws Exception {
        long submission = insertSubmission("WA");
        triggers.trigger(1L, submission);
        AiDiagnosisTask task = mapper.findBySubmissionId(submission);
        CountDownLatch ready = new CountDownLatch(8);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> claims = java.util.stream.IntStream.range(0, 8).mapToObj(index -> pool.submit(() -> {
                ready.countDown();
                go.await();
                LocalDateTime now = LocalDateTime.now();
                return mapper.claim(task.getId(), "worker-" + index, now.plusMinutes(3), now);
            })).toList();
            ready.await();
            go.countDown();
            long winners = claims.stream().mapToInt(value -> {
                try { return value.get(); } catch (Exception e) { throw new RuntimeException(e); }
            }).filter(value -> value == 1).count();
            assertEquals(1, winners);
            AiDiagnosisTask claimed = mapper.selectOneById(task.getId());
            assertEquals(1, claimed.getAttemptCount());
            assertEquals(0, mapper.complete(task.getId(), "different-worker", 1, "{}", LocalDateTime.now()));
            assertNull(mapper.selectOneById(task.getId()).getResultJson());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void historyReturnsTheOwnersRealTaskState() {
        long submission = insertSubmission("CE");
        triggers.trigger(1L, submission);

        var page = historyService.page(1L, 1, 20, null, null, null);

        assertEquals(1, page.total());
        assertEquals("QUEUED", page.records().get(0).diagnosisStatus());
        org.junit.jupiter.api.Assertions.assertNull(page.records().get(0).diagnosis());
        assertEquals(0, historyService.page(99L, 1, 20, null, null, null).total());
    }

    @Test
    void triggerRejectsIneligibleSubmissionsAndCreatesAnOutboxEvent() {
        long accepted = insertSubmission("WA");
        long acceptedSubmission = insertSubmission("AC");
        assertTrue(triggers.trigger(1L, accepted).accepted());
        assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM ai_diagnosis_outbox", Long.class));
        assertThrows(BizException.class, () -> triggers.trigger(1L, acceptedSubmission));
        assertThrows(BizException.class, () -> triggers.trigger(1L, accepted + 1000));
        assertThrows(BizException.class, () -> triggers.trigger(2L, accepted));
    }

    @Test
    void onlySufficientCompletedResultsEnterInsightCounts() throws Exception {
        long sufficientSubmission = insertSubmission("WA");
        triggers.trigger(1L, sufficientSubmission);
        AiDiagnosisTask sufficient = mapper.findBySubmissionId(sufficientSubmission);
        LocalDateTime now = LocalDateTime.now();
        assertTrue(mapper.claim(sufficient.getId(), "worker", now.plusMinutes(3), now) == 1);
        sufficient = mapper.selectOneById(sufficient.getId());
        AiDiagnosisContext context = new AiDiagnosisContext(
            "title", "desc", "in", "out", "1", "1", List.of("binary-search"), "cpp", "WA",
            0, 0, 1000, 256, "mismatch", List.of(),
            List.of(new AiDiagnosisContext.NumberedCode(1, "code", List.of())));
        AiDiagnosisResult result = new AiDiagnosisResult(AiDiagnosisCategory.BOUNDARY_ERROR, "summary", "analysis",
            AiDiagnosisEvidenceSufficiency.SUFFICIENT,
            List.of(new AiDiagnosisResult.Evidence(1, 1, "evidence")), List.of("fix"), null);
        String resultJson = new tools.jackson.databind.ObjectMapper().writeValueAsString(result);
        assertTrue(completionService.complete(sufficient, "worker", 1, context, result, resultJson,
            "legacy-prompt", "legacy-model", "result-v2", now));
        assertEquals(1L, jdbc.queryForObject(
            "SELECT change_version FROM recommendation_refresh_task WHERE user_id = 1", Long.class));
        jdbc.update("UPDATE ai_diagnosis_task SET result_json = NULL WHERE id = ?", sufficient.getId());
        AiDiagnosisVO restored = queryService.get(1L, sufficientSubmission);
        assertEquals("COMPLETED", restored.status());
        assertEquals("summary", restored.result().summary());
        var restoredHistory = historyService.page(1L, 1, 20, null, null, null);
        assertEquals("summary", restoredHistory.records().get(0).diagnosis().summary());

        long insufficientSubmission = insertSubmission("WA");
        triggers.trigger(1L, insufficientSubmission);
        AiDiagnosisTask insufficient = mapper.findBySubmissionId(insufficientSubmission);
        assertTrue(mapper.claim(insufficient.getId(), "worker-2", now.plusMinutes(3), now) == 1);
        insufficient = mapper.selectOneById(insufficient.getId());
        AiDiagnosisResult uncertain = new AiDiagnosisResult(AiDiagnosisCategory.LOGIC_ERROR, "summary", "analysis",
            AiDiagnosisEvidenceSufficiency.INSUFFICIENT, List.of(), List.of("debug"), null);
        assertTrue(completionService.complete(insufficient, "worker-2", 1, context, uncertain, "{}",
            "legacy-prompt", "legacy-model", "result-v2", now));
        // 证据不足的归因从未参与推荐，不应重复标脏学情。
        assertEquals(1L, jdbc.queryForObject(
            "SELECT change_version FROM recommendation_refresh_task WHERE user_id = 1", Long.class));

        var categories = insightService.categories(1L, now.minusMinutes(1), now.plusMinutes(1));
        assertEquals(1, categories.size());
        assertEquals("BOUNDARY_ERROR", categories.get(0).getLabel());
        assertEquals(1L, categories.get(0).getTotal());
        var tags = insightService.knowledgeTags(1L, now.minusMinutes(1), now.plusMinutes(1));
        assertEquals("binary-search", tags.get(0).getLabel());

        assertTrue(triggers.trigger(1L, sufficientSubmission).accepted());
        assertEquals("QUEUED", mapper.findBySubmissionId(sufficientSubmission).getStatus());
        assertEquals(0L, jdbc.queryForObject(
            "SELECT COUNT(*) FROM ai_diagnosis_result WHERE submission_id = ?", Long.class, sufficientSubmission));
        assertEquals(0L, jdbc.queryForObject("""
            SELECT COUNT(*) FROM ai_diagnosis_knowledge_tag k
              LEFT JOIN ai_diagnosis_result r ON r.id = k.result_id WHERE r.id IS NULL
            """, Long.class));
    }

    private long insertSubmission(String status) {
        jdbc.update("""
            INSERT INTO judge_submission (user_id, problem_id, language, code, status)
            VALUES (?, ?, ?, ?, ?)
            """, 1L, 3L, "cpp", "int main(){}", status);
        return jdbc.queryForObject("SELECT MAX(id) FROM judge_submission", Long.class);
    }
}

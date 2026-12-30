package com.codeleap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.codeleap.judge.GoJudgeClient;
import com.codeleap.judge.JudgeLanguage;
import com.codeleap.problem.job.ProblemImportJobProcessor;
import com.codeleap.problem.job.ProblemImportPersistenceService;
import com.codeleap.problem.job.ProblemAsyncJobRepository;
import com.codeleap.problem.job.ProblemPublishJobProcessor;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Exercises durable task creation and direct worker execution without requiring a live broker. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ProblemAsyncJobFlowTests.FakeJudgeConfig.class)
class ProblemAsyncJobFlowTests {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired SysUserMapper userMapper;
    @Autowired ProblemImportJobProcessor importProcessor;
    @Autowired ProblemPublishJobProcessor publishProcessor;
    @Autowired ProblemAsyncJobRepository repository;
    @Autowired ProblemImportPersistenceService importPersistenceService;

    @Test
    void importIsIdempotentAndInvalidWorkbookBecomesTerminalFailureWithReport() throws Exception {
        String admin = adminLogin("async-import-admin");
        MockMultipartFile invalid = new MockMultipartFile("file", "broken.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "not an excel file".getBytes(StandardCharsets.UTF_8));
        String first = createImport(admin, invalid, "same-import-key");
        String repeated = createImport(admin, invalid, "same-import-key");
        assertEquals(first, repeated);
        assertEquals(1, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_async_job WHERE job_id = ?", Integer.class, first));
        assertEquals(1, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_async_outbox WHERE job_id = ?", Integer.class, first));

        importProcessor.process(first);

        assertEquals(1, jdbc.queryForObject(
            "SELECT attempt_count FROM problem_async_job WHERE job_id = ?", Integer.class, first));
        assertEquals("FAILED", jdbc.queryForObject(
            "SELECT status FROM problem_async_job WHERE job_id = ?", String.class, first));
        assertNotNull(jdbc.queryForObject(
            "SELECT result_object_key FROM problem_async_job WHERE job_id = ?", String.class, first));
        mvc.perform(get("/admin/problem-jobs/" + first).header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("FAILED"))
            .andExpect(jsonPath("$.data.reportAvailable").value(true));
    }

    @Test
    void expiredCancelRequestIsFinalizedAndCompletedJobsAreNotRestoredAsActive() throws Exception {
        String admin = adminLogin("async-cancel-admin");
        MockMultipartFile invalid = new MockMultipartFile("file", "cancel.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "not an excel file".getBytes(StandardCharsets.UTF_8));
        String expired = createImport(admin, invalid, "expired-cancel");
        jdbc.update("UPDATE problem_async_job SET status = 'CANCEL_REQUESTED', lease_until = ? "
                + "WHERE job_id = ?", LocalDateTime.now().minusMinutes(1), expired);

        assertEquals(1, repository.cancelExpiredImportRequests(LocalDateTime.now()));
        assertEquals("CANCELED", jdbc.queryForObject(
            "SELECT status FROM problem_async_job WHERE job_id = ?", String.class, expired));

        String waiting = createImport(admin, invalid, "waiting-cancel");
        jdbc.update("UPDATE problem_async_job SET status = 'CANCEL_REQUESTED' WHERE job_id = ?", waiting);
        importProcessor.process(waiting);
        assertEquals("CANCELED", jdbc.queryForObject(
            "SELECT status FROM problem_async_job WHERE job_id = ?", String.class, waiting));

        String race = createImport(admin, invalid, "persistence-cancel");
        jdbc.update("UPDATE problem_async_job SET status = 'CANCEL_REQUESTED', lease_until = ? "
            + "WHERE job_id = ?", LocalDateTime.now().plusMinutes(1), race);
        assertEquals(-1, importPersistenceService.importAndComplete(
            race, "cancel.xlsx", "not an excel file".getBytes(StandardCharsets.UTF_8)));
        assertEquals("CANCELED", jdbc.queryForObject(
            "SELECT status FROM problem_async_job WHERE job_id = ?", String.class, race));

        mvc.perform(get("/admin/problem-jobs")
                .header("Authorization", "Bearer " + admin)
                .param("activeOnly", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void publishRunsInWorkerReusesCandidateAndIsIdempotentOnDuplicateDelivery() throws Exception {
        String admin = adminLogin("async-publish-admin");
        long problemId = createDraft(admin, "Async publish problem", "int main(){return 0;}");
        addCase(admin, problemId, "1 2", "3");
        String response = mvc.perform(post("/admin/problem-publish-jobs")
                .header("Authorization", "Bearer " + admin)
                .header("Idempotency-Key", "publish-once")
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("problemIds", List.of(problemId)))))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.data.status").value("QUEUED"))
            .andReturn().getResponse().getContentAsString();
        String jobId = om.readTree(response).path("data").path("jobId").asText();
        String itemId = jdbc.queryForObject(
            "SELECT item_id FROM problem_publish_job_item WHERE job_id = ?", String.class, jobId);

        FakeJudgeConfig.resetConcurrencyObservation();
        publishProcessor.process(jobId, itemId);
        Long versionId = jdbc.queryForObject(
            "SELECT published_version_id FROM problem WHERE id = ?", Long.class, problemId);
        assertNotNull(versionId);
        assertEquals("SUCCEEDED", jdbc.queryForObject(
            "SELECT status FROM problem_async_job WHERE job_id = ?", String.class, jobId));
        assertEquals(1, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_version WHERE problem_id = ?", Integer.class, problemId));
        assertEquals(2, FakeJudgeConfig.maxConcurrentCompiles());

        publishProcessor.process(jobId, itemId);
        assertEquals(versionId, jdbc.queryForObject(
            "SELECT published_version_id FROM problem WHERE id = ?", Long.class, problemId));
        assertEquals(1, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_version WHERE problem_id = ?", Integer.class, problemId));
    }

    @Test
    void unavailableJudgeLeavesPublishItemRetryableInsteadOfValidationFailure() throws Exception {
        String admin = adminLogin("async-retry-admin");
        long problemId = createDraft(admin, "Retry publish problem", "UNAVAILABLE");
        addCase(admin, problemId, "1 2", "3");
        String response = mvc.perform(post("/admin/problem-publish-jobs")
                .header("Authorization", "Bearer " + admin)
                .header("Idempotency-Key", "publish-retry")
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("problemIds", List.of(problemId)))))
            .andExpect(status().isAccepted())
            .andReturn().getResponse().getContentAsString();
        String jobId = om.readTree(response).path("data").path("jobId").asText();
        String itemId = jdbc.queryForObject(
            "SELECT item_id FROM problem_publish_job_item WHERE job_id = ?", String.class, jobId);

        FakeJudgeConfig.resetConcurrencyObservation();
        FakeJudgeConfig.setUnavailable(true);
        publishProcessor.process(jobId, itemId);

        assertEquals("WAITING", jdbc.queryForObject(
            "SELECT status FROM problem_publish_job_item WHERE item_id = ?", String.class, itemId));
        assertTrue(jdbc.queryForObject(
            "SELECT attempt_count FROM problem_publish_job_item WHERE item_id = ?", Integer.class, itemId) == 1);
        assertTrue(jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_async_outbox WHERE job_id = ?", Integer.class, jobId) >= 2);
        assertEquals("RUNNING", jdbc.queryForObject(
            "SELECT status FROM problem_async_job WHERE job_id = ?", String.class, jobId));

        Map<JudgeLanguage, Integer> passedCompiles = new LinkedHashMap<>();
        for (JudgeLanguage language : JudgeLanguage.values()) {
            if (language != JudgeLanguage.CPP) {
                passedCompiles.put(language, FakeJudgeConfig.compileCount(language));
                assertTrue(passedCompiles.get(language) > 0);
            }
        }

        FakeJudgeConfig.setUnavailable(false);
        publishProcessor.process(jobId, itemId);

        assertEquals("PUBLISHED", jdbc.queryForObject(
            "SELECT status FROM problem_publish_job_item WHERE item_id = ?", String.class, itemId));
        assertEquals(5, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_version_validation WHERE status = 'PASSED' "
                + "AND version_id IN (SELECT candidate_version_id FROM problem_publish_job_item "
                + "WHERE item_id = ?)", Integer.class, itemId));
        assertEquals(2, FakeJudgeConfig.compileCount(JudgeLanguage.CPP));
        for (Map.Entry<JudgeLanguage, Integer> passed : passedCompiles.entrySet()) {
            assertEquals(passed.getValue(), FakeJudgeConfig.compileCount(passed.getKey()),
                "passed language should be reused: " + passed.getKey());
        }
    }

    @Test
    void contentEditedAfterSubmissionConflictsInsteadOfPublishingNewWorkingCopy() throws Exception {
        String admin = adminLogin("async-conflict-admin");
        long problemId = createDraft(admin, "Changed after submit", "int main(){return 0;}");
        addCase(admin, problemId, "1 2", "3");
        String response = mvc.perform(post("/admin/problem-publish-jobs")
                .header("Authorization", "Bearer " + admin)
                .header("Idempotency-Key", "publish-conflict")
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("problemIds", List.of(problemId)))))
            .andExpect(status().isAccepted())
            .andReturn().getResponse().getContentAsString();
        String jobId = om.readTree(response).path("data").path("jobId").asText();
        String itemId = jdbc.queryForObject(
            "SELECT item_id FROM problem_publish_job_item WHERE job_id = ?", String.class, jobId);

        addCase(admin, problemId, "4 5", "9");
        publishProcessor.process(jobId, itemId);

        assertEquals("CONFLICT", jdbc.queryForObject(
            "SELECT status FROM problem_publish_job_item WHERE item_id = ?", String.class, itemId));
        assertEquals(0, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem_version WHERE problem_id = ?", Integer.class, problemId));
    }

    private String createImport(String token, MockMultipartFile file, String key) throws Exception {
        String response = mvc.perform(multipart("/admin/problem-import-jobs")
                .file(file)
                .header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", key))
            .andExpect(status().isAccepted())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").path("jobId").asText();
    }

    private long createDraft(String token, String title, String cppSolution) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("difficulty", 1);
        body.put("type", "PROGRAMMING");
        body.put("skillCategory", "ALGORITHM");
        body.put("description", "sum two integers");
        body.put("inputDesc", "two integers");
        body.put("outputDesc", "sum");
        body.put("sampleInput", "1 2");
        body.put("sampleOutput", "3");
        body.put("timeLimitMs", 1000);
        body.put("memoryLimitMb", 256);
        body.put("tagIds", List.of());
        body.put("templates", List.of("cpp", "java", "python", "rust", "javascript").stream()
            .map(lang -> Map.of("language", lang, "code", "template")).toList());
        body.put("referenceAnswer", "read and add");
        body.put("referenceSolutions", new LinkedHashMap<>(Map.of(
            "cpp", cppSolution,
            "java", "class Main{}",
            "python", "print(3)",
            "rust", "fn main(){}",
            "javascript", "console.log(3);")));
        body.put("hints", new ArrayList<>(List.of("add the inputs")));
        String response = mvc.perform(post("/admin/problems")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(body)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").asLong();
    }

    private void addCase(String token, long problemId, String input, String output) throws Exception {
        mvc.perform(post("/admin/problems/" + problemId + "/test-cases")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("input", input, "output", output))))
            .andExpect(status().isOk());
    }

    private String adminLogin(String username) throws Exception {
        SysUser admin = new SysUser();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setNickname(username);
        admin.setStatus(0);
        admin.setGender(0);
        admin.setDeleted(0);
        userMapper.insertSelective(admin);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) "
            + "SELECT ?, id FROM sys_role WHERE role_code = 'ADMIN'", admin.getId());
        String body = mvc.perform(post("/user/login")
                .contentType(APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"admin123\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("token").asText();
    }

    @TestConfiguration
    static class FakeJudgeConfig {
        private static final AtomicInteger ACTIVE_COMPILES = new AtomicInteger();
        private static final AtomicInteger MAX_COMPILES = new AtomicInteger();
        private static final Map<JudgeLanguage, AtomicInteger> COMPILE_COUNTS = new ConcurrentHashMap<>();
        private static final AtomicBoolean UNAVAILABLE = new AtomicBoolean();

        static void resetConcurrencyObservation() {
            ACTIVE_COMPILES.set(0);
            MAX_COMPILES.set(0);
            COMPILE_COUNTS.clear();
            UNAVAILABLE.set(false);
        }

        static int maxConcurrentCompiles() {
            return MAX_COMPILES.get();
        }

        static void setUnavailable(boolean unavailable) {
            UNAVAILABLE.set(unavailable);
        }

        static int compileCount(JudgeLanguage language) {
            return COMPILE_COUNTS.getOrDefault(language, new AtomicInteger()).get();
        }

        @Bean
        @Primary
        GoJudgeClient problemJobFakeJudge() {
            return new GoJudgeClient("") {
                @Override
                public Result compile(JudgeLanguage language, String code) {
                    COMPILE_COUNTS.computeIfAbsent(language, ignored -> new AtomicInteger()).incrementAndGet();
                    if (code.contains("UNAVAILABLE") && UNAVAILABLE.get()) {
                        throw new IllegalStateException("judge temporarily unavailable");
                    }
                    int active = ACTIVE_COMPILES.incrementAndGet();
                    MAX_COMPILES.accumulateAndGet(active, Math::max);
                    try {
                        Thread.sleep(80);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        ACTIVE_COMPILES.decrementAndGet();
                    }
                    return new Result("Accepted", 0, 1_000_000L, 1024L, 1_000_000L,
                        Map.of(), Map.of("main", "file-1", "Main.jar", "file-jar"));
                }

                @Override
                public List<Result> runBatch(JudgeLanguage language, String fileId, String code,
                                             List<RunSpec> cases, int timeLimitMs, int memoryLimitMb) {
                    return cases.stream().map(item -> new Result("Accepted", 0, 2_000_000L, 2048L,
                        2_000_000L, Map.of("stdout", item.expectedOutput()), null)).toList();
                }

                @Override public void deleteFile(String fileId) { }
            };
        }
    }
}

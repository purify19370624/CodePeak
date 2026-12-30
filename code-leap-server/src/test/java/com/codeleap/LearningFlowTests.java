package com.codeleap;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import com.codeleap.answer.entity.ProblemAnswer;
import com.codeleap.answer.entity.ProblemReferenceSolution;
import com.codeleap.answer.mapper.ProblemAnswerMapper;
import com.codeleap.answer.mapper.ProblemReferenceSolutionMapper;
import com.codeleap.judge.JudgeCaseResult;
import com.codeleap.judge.JudgeCaseResultMapper;
import com.codeleap.judge.JudgeSubmission;
import com.codeleap.judge.JudgeSubmissionMapper;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.entity.ProblemHint;
import com.codeleap.problem.entity.ProblemTag;
import com.codeleap.problem.mapper.KnowledgeTagMapper;
import com.codeleap.problem.mapper.ProblemHintMapper;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.problem.mapper.ProblemTagMapper;
import com.codeleap.support.ProblemVersionTestSupport;
import com.codeleap.support.QueryCountInterceptor;
import com.codeleap.support.CapturingEmailSender;
import com.codeleap.user.dto.EmailCodePurpose;
import com.codeleap.learning.LearningService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** 诊断、自由提示、任意提交解锁答案、复习标记、掌握判定和下一题选择的完整学习闭环。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(LearningFlowTests.QueryCountConfig.class)
class LearningFlowTests {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate jdbc;
    @Autowired ProblemMapper problemMapper;
    @Autowired ProblemAnswerMapper answerMapper;
    @Autowired ProblemReferenceSolutionMapper solutionMapper;
    @Autowired ProblemHintMapper hintMapper;
    @Autowired ProblemTagMapper problemTagMapper;
    @Autowired KnowledgeTagMapper tagMapper;
    @Autowired JudgeSubmissionMapper submissionMapper;
    @Autowired JudgeCaseResultMapper caseResultMapper;
    @Autowired LearningService learningService;
    @Autowired QueryCountInterceptor queryCount;
    @Autowired CapturingEmailSender emailSender;

    @Test
    void anySubmissionUnlocksReferenceAndHintsAreFreelyAvailable() throws Exception {
        Session learner = register("learning_owner");
        Session independent = register("learning_independent");
        Session compileOnly = register("learning_compile_only");
        KnowledgeTag tag = createTag("双指针学习闭环");
        PublishedProblem first = createPublished("学习闭环题一", tag.getId(),
            "先检查左右指针移动条件", "用最小样例逐步跟踪指针");
        PublishedProblem next = createPublished("学习闭环题二", tag.getId(), "提示一", "提示二");

        // 编译错误同样算提交过一次，可以立即查看答案；提示始终全部可用。
        insertSubmission(compileOnly.id, first, "CE", LocalDateTime.now().minusMinutes(4));
        insertSubmission(compileOnly.id, first, "CE", LocalDateTime.now().minusMinutes(3));
        mvc.perform(get("/answer/" + first.problemId + "/access")
                .header("Authorization", "Bearer " + compileOnly.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.failedAttempts").value(2))
            .andExpect(jsonPath("$.data.availableHintCount").value(2))
            .andExpect(jsonPath("$.data.unlocked").value(true));

        mvc.perform(get("/learning/problems/" + first.problemId).header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.masteryStatus").value("NOT_STARTED"))
            .andExpect(jsonPath("$.data.hintCount").value(2))
            .andExpect(jsonPath("$.data.availableHintCount").value(2));

        // 没有提交过也可以任意查看全部提示，不再按失败次数逐级开放。
        mvc.perform(get("/learning/problems/" + first.problemId + "/hints/1")
                .header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("先检查左右指针移动条件"));
        mvc.perform(get("/learning/problems/" + first.problemId + "/hints/2")
                .header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("用最小样例逐步跟踪指针"));

        LocalDateTime now = LocalDateTime.now().withNano(0);
        JudgeSubmission firstFailure = insertSubmission(learner.id, first, "WA", now.minusMinutes(30));
        insertCase(firstFailure.getId(), "WA", 2);
        mvc.perform(get("/learning/problems/" + first.problemId).header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.masteryStatus").value("LEARNING"))
            .andExpect(jsonPath("$.data.diagnosis.category").value("WRONG_ANSWER"))
            .andExpect(jsonPath("$.data.diagnosis.failedCaseNo").value(2))
            .andExpect(jsonPath("$.data.availableHintCount").value(2))
            .andExpect(jsonPath("$.data.referenceUnlocked").value(true));

        mvc.perform(get("/learning/problems/" + first.problemId + "/hints/1")
                .header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("先检查左右指针移动条件"));
        mvc.perform(get("/learning/problems/" + first.problemId + "/hints/2")
                .header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("用最小样例逐步跟踪指针"));

        insertSubmission(learner.id, first, "CE", now.minusMinutes(20));
        mvc.perform(get("/answer/" + first.problemId + "/access")
                .header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.unlocked").value(true))
            .andExpect(jsonPath("$.data.failedAttempts").value(2))
            .andExpect(jsonPath("$.data.availableHintCount").value(2));
        mvc.perform(get("/answer/" + first.problemId)
                .header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.solutions.cpp").value("return 0;"));

        insertSubmission(learner.id, first, "AC", now.minusMinutes(10));
        mvc.perform(get("/learning/problems/" + first.problemId).header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.masteryStatus").value("NEEDS_REVIEW"))
            .andExpect(jsonPath("$.data.nextReviewAt").isNotEmpty())
            .andExpect(jsonPath("$.data.nextProblem.id").value(next.problemId));

        // 新用户尚无提交时，学习状态查询只包含版本、提交和提示数量查询。
        queryCount.reset();
        learningService.overview(independent.id, first.problemId);
        int initialQueries = queryCount.get();
        assertTrue(initialQueries <= 4, "首次学习状态查询出现回归：" + initialQueries + " 条 SQL");

        mvc.perform(get("/learning/dashboard").header("Authorization", "Bearer " + learner.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalStudied").value(1))
            .andExpect(jsonPath("$.data.needsReview").value(1))
            .andExpect(jsonPath("$.data.mastered").value(0))
            .andExpect(jsonPath("$.data.recentDiagnoses.length()").value(0));

        // 列表默认只返回错误提交；AC 即使时间、标题都命中也不能进入错因诊断。
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("pageNum", "1").param("pageSize", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.pages").value(2))
            .andExpect(jsonPath("$.data.records.length()").value(1))
            .andExpect(jsonPath("$.data.records[0].submissionStatus").value("CE"))
            .andExpect(jsonPath("$.data.records[0].diagnosisStatus").value("NONE"));
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("keyword", "已通过"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("keyword", "WA"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].submissionStatus").value("WA"));
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("keyword", "学习闭环题一"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(2));
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("startTime", now.minusMinutes(25).toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].submissionStatus").value("CE"));
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("endTime", now.minusMinutes(25).toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].submissionStatus").value("WA"));
        mvc.perform(get("/learning/diagnoses").header("Authorization", "Bearer " + learner.token)
                .param("startTime", now.toString())
                .param("endTime", now.minusDays(1).toString()))
            .andExpect(status().isBadRequest());

        // 错因列表对版本、测试点均批量查询，不随提交条数线性增加 SQL。
        queryCount.reset();
        learningService.diagnosisPage(learner.id, 1, 50, null, null, null);
        int diagnosisQueries = queryCount.get();
        assertTrue(diagnosisQueries <= 3, "错因列表出现 N+1：" + diagnosisQueries + " 条 SQL");

        queryCount.reset();
        learningService.dashboard(learner.id);
        int dashboardQueries = queryCount.get();
        assertTrue(dashboardQueries <= 4, "学习汇总查询过多：" + dashboardQueries + " 条 SQL");

        // 没有借助提示或参考答案的一次 AC 才记为独立掌握。
        insertSubmission(independent.id, first, "AC", LocalDateTime.now());
        mvc.perform(get("/learning/problems/" + first.problemId).header("Authorization", "Bearer " + independent.token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.masteryStatus").value("MASTERED"))
            .andExpect(jsonPath("$.data.nextAction").value(org.hamcrest.Matchers.containsString("独立通过")));
    }

    private PublishedProblem createPublished(String title, long tagId, String hint1, String hint2) {
        Problem problem = new Problem();
        problem.setTitle(title);
        problem.setDifficulty(1);
        problem.setProblemType("PROGRAMMING");
        problem.setDescription("两个整数求和");
        problem.setTimeLimitMs(1000);
        problem.setMemoryLimitMb(256);
        problem.setDeleted(0);
        problemMapper.insertSelective(problem);
        ProblemAnswer answer = new ProblemAnswer();
        answer.setProblemId(problem.getId());
        answer.setReferenceAnswer("参考思路：直接相加");
        answerMapper.insertSelective(answer);
        for (String language : java.util.List.of("cpp", "java", "python", "rust", "javascript")) {
            ProblemReferenceSolution solution = new ProblemReferenceSolution();
            solution.setProblemId(problem.getId());
            solution.setLanguage(language);
            solution.setCode("return 0;");
            solution.setVerified(0);
            solutionMapper.insertSelective(solution);
        }
        insertHint(problem.getId(), 1, hint1);
        insertHint(problem.getId(), 2, hint2);
        ProblemTag link = new ProblemTag();
        link.setProblemId(problem.getId());
        link.setTagId(tagId);
        problemTagMapper.insertSelective(link);
        jdbc.update("INSERT INTO problem_test_case (problem_id, input, output) VALUES (?, '1 2', '3')", problem.getId());
        long versionId = ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());
        return new PublishedProblem(problem.getId(), versionId);
    }

    private KnowledgeTag createTag(String name) {
        KnowledgeTag tag = new KnowledgeTag();
        tag.setName(name);
        tagMapper.insertSelective(tag);
        return tag;
    }

    private void insertHint(long problemId, int no, String content) {
        ProblemHint hint = new ProblemHint();
        hint.setProblemId(problemId);
        hint.setHintNo(no);
        hint.setContent(content);
        hintMapper.insertSelective(hint);
    }

    private JudgeSubmission insertSubmission(long userId, PublishedProblem problem, String status, LocalDateTime time) {
        JudgeSubmission submission = new JudgeSubmission();
        submission.setUserId(userId);
        submission.setProblemId(problem.problemId);
        submission.setProblemVersionId(problem.versionId);
        submission.setLanguage("cpp");
        submission.setCode("int main(){}");
        submission.setStatus(status);
        submission.setTimeUsedMs(2);
        submission.setMemoryUsedKb(128);
        submission.setCreateTime(time);
        submission.setFinishedAt(time.plusSeconds(1));
        submission.setAttemptCount(1);
        submissionMapper.insertSelective(submission);
        return submission;
    }

    private void insertCase(long submissionId, String status, int caseNo) {
        JudgeCaseResult row = new JudgeCaseResult();
        row.setSubmissionId(submissionId);
        row.setCaseNo(caseNo);
        row.setStatus(status);
        row.setTimeUsedMs(2);
        row.setMemoryUsedKb(128);
        row.setCreateTime(LocalDateTime.now());
        caseResultMapper.insertSelective(row);
    }

    private Session register(String username) throws Exception {
        String email = username + "@example.com";
        mvc.perform(post("/user/email/code").contentType(APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"purpose\":\"REGISTER\"}".formatted(email)))
            .andExpect(status().isOk());
        String code = emailSender.lastCode(email, EmailCodePurpose.REGISTER);
        String response = mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"pass1234\",\"email\":\"%s\",\"code\":\"%s\"}"
                    .formatted(username, email, code)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id = om.readTree(response).path("data").path("id").asLong();
        String login = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"pass1234\"}".formatted(username)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Session(id, om.readTree(login).path("data").path("token").asText());
    }

    private record Session(long id, String token) {
    }

    private record PublishedProblem(long problemId, long versionId) {
    }

    @TestConfiguration
    static class QueryCountConfig {
        @Bean
        QueryCountInterceptor queryCountInterceptor() {
            return new QueryCountInterceptor();
        }
    }
}

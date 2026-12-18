package com.codeleap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.codeleap.answer.entity.ProblemAnswer;
import com.codeleap.answer.entity.ProblemReferenceSolution;
import com.codeleap.answer.mapper.ProblemAnswerMapper;
import com.codeleap.answer.mapper.ProblemReferenceSolutionMapper;
import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.support.ProblemVersionTestSupport;
import com.codeleap.support.CapturingEmailSender;
import com.codeleap.user.dto.EmailCodePurpose;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** 参考答案必须由服务端按“当前用户本人是否提交过”进行解锁。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnswerFlowTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ProblemMapper problemMapper;
    @Autowired
    ProblemAnswerMapper answerMapper;
    @Autowired
    ProblemReferenceSolutionMapper solutionMapper;
    @Autowired
    CapturingEmailSender emailSender;

    @Test
    void referenceAnswerUnlocksAfterOwnSubmissionOnly() throws Exception {
        Problem problem = createProblem("答案解锁测试");
        ProblemAnswer answer = new ProblemAnswer();
        answer.setProblemId(problem.getId());
        answer.setReferenceAnswer("SECRET_REFERENCE_ANSWER");
        answerMapper.insertSelective(answer);
        addSolutions(problem.getId());
        long versionId = ProblemVersionTestSupport.publishCurrent(jdbc, problem.getId());

        String owner = registerAndLogin("answer_owner", "answer_owner");
        String other = registerAndLogin("answer_other", "answer_other");
        long ownerId = jdbc.queryForObject(
            "SELECT id FROM sys_user WHERE username = ? AND deleted = 0", Long.class, "answer_owner");

        mvc.perform(get("/answer/" + problem.getId() + "/access")
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.unlocked").value(false))
            .andExpect(jsonPath("$.data.failedAttempts").value(0));
        mvc.perform(get("/answer/" + problem.getId())
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.message").value("先完成两次未通过尝试（其中至少一次能够运行）或直接通过本题，再查看完整参考答案"));

        String detail = mvc.perform(get("/problem/" + problem.getId())
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        assertFalse(detail.contains("SECRET_REFERENCE_ANSWER"));

        // 第一次有效失败只开放提示，完整答案仍需再尝试一次或直接通过。
        jdbc.update("""
            INSERT INTO judge_submission
                (user_id, problem_id, problem_version_id, language, code, status, time_used_ms, memory_used_kb, create_time)
            VALUES (?, ?, ?, 'cpp', 'int main(){}', 'WA', 0, 0, CURRENT_TIMESTAMP)
            """, ownerId, problem.getId(), versionId);

        mvc.perform(get("/answer/" + problem.getId() + "/access")
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.unlocked").value(false))
            .andExpect(jsonPath("$.data.failedAttempts").value(1))
            .andExpect(jsonPath("$.data.availableHintCount").value(1));
        mvc.perform(get("/answer/" + problem.getId())
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isForbidden());

        jdbc.update("""
            INSERT INTO judge_submission
                (user_id, problem_id, problem_version_id, language, code, status, time_used_ms, memory_used_kb, create_time)
            VALUES (?, ?, ?, 'cpp', 'int main(){return 0;}', 'CE', 0, 0, CURRENT_TIMESTAMP)
            """, ownerId, problem.getId(), versionId);
        mvc.perform(get("/answer/" + problem.getId() + "/access")
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.unlocked").value(true))
            .andExpect(jsonPath("$.data.submissionCount").value(2));
        String body = mvc.perform(get("/answer/" + problem.getId())
                .header("Authorization", "Bearer " + owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.problemId").value(problem.getId()))
            .andExpect(jsonPath("$.data.solutions.cpp").value("return 1;"))
            .andReturn().getResponse().getContentAsString();
        assertTrue(body.contains("SECRET_REFERENCE_ANSWER"));

        mvc.perform(get("/answer/" + problem.getId())
                .header("Authorization", "Bearer " + other))
            .andExpect(status().isForbidden());
    }

    @Test
    void normalUserCannotUseAdminAnswerApi() throws Exception {
        Problem problem = createProblem("答案维护测试");
        ProblemAnswer answer = new ProblemAnswer();
        answer.setProblemId(problem.getId());
        answer.setReferenceAnswer("第一版答案");
        answerMapper.insertSelective(answer);
        addSolutions(problem.getId());

        String user = registerAndLogin("answer_admin_denied", "answer_admin_denied");
        mvc.perform(get("/admin/problems/" + problem.getId() + "/answer")
                .header("Authorization", "Bearer " + user))
            .andExpect(status().isForbidden());
    }

    private Problem createProblem(String title) {
        Problem problem = new Problem();
        problem.setTitle(title);
        problem.setDifficulty(1);
        problem.setProblemType("PROGRAMMING");
        problem.setTimeLimitMs(1000);
        problem.setMemoryLimitMb(256);
        problem.setDeleted(0);
        problemMapper.insertSelective(problem);
        return problem;
    }

    private String registerAndLogin(String username, String password) throws Exception {
        String email = username + "@example.com";
        mvc.perform(post("/user/email/code").contentType(APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"purpose\":\"REGISTER\"}".formatted(email)))
           .andExpect(status().isOk());
        String code = emailSender.lastCode(email, EmailCodePurpose.REGISTER);
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\",\"email\":\"%s\",\"code\":\"%s\"}"
                    .formatted(username, password, email, code)))
            .andExpect(status().isOk());
        String response = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").path("token").asText();
    }

    private void addSolutions(Long problemId) {
        for (String language : java.util.List.of("cpp", "java", "python", "rust", "javascript")) {
            ProblemReferenceSolution solution = new ProblemReferenceSolution();
            solution.setProblemId(problemId);
            solution.setLanguage(language);
            solution.setCode("return 1;");
            solution.setVerified(1);
            solutionMapper.insertSelective(solution);
        }
    }
}

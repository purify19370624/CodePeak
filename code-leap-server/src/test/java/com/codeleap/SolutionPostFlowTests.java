package com.codeleap;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.mapper.ProblemMapper;
import com.codeleap.support.CapturingEmailSender;
import com.codeleap.user.dto.EmailCodePurpose;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** 用户题解在当前页面内发布、列表读取和详情读取。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SolutionPostFlowTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    ProblemMapper problemMapper;
    @Autowired
    CapturingEmailSender emailSender;

    @Test
    void userCanPublishAndReadSolutionWithoutLeavingProblemPage() throws Exception {
        Problem problem = createProblem("用户题解测试");
        String alice = registerAndLogin("solution_alice", "solution_alice");
        String bob = registerAndLogin("solution_bob", "solution_bob");

        String createdBody = mvc.perform(post("/answer/" + problem.getId() + "/solutions")
                .header("Authorization", "Bearer " + alice)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of(
                    "title", "一次遍历统计度数",
                    "content", "记录每个端点出现的次数，最后取最大值。",
                    "language", "cpp",
                    "code", "for (auto& edge : edges) ++degree[edge[0]];"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("一次遍历统计度数"))
            .andExpect(jsonPath("$.data.authorName").value("solution_alice"))
            .andExpect(jsonPath("$.data.mine").value(true))
            .andExpect(jsonPath("$.data.code").value("for (auto& edge : edges) ++degree[edge[0]];"))
            .andReturn().getResponse().getContentAsString();
        long solutionId = om.readTree(createdBody).path("data").path("id").asLong();

        mvc.perform(get("/answer/" + problem.getId() + "/solutions")
                .header("Authorization", "Bearer " + bob))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(solutionId))
            .andExpect(jsonPath("$.data.records[0].excerpt").value("记录每个端点出现的次数，最后取最大值。"))
            .andExpect(jsonPath("$.data.records[0].mine").value(false));

        mvc.perform(get("/answer/solutions/" + solutionId)
                .header("Authorization", "Bearer " + bob))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("记录每个端点出现的次数，最后取最大值。"))
            .andExpect(jsonPath("$.data.mine").value(false))
            .andExpect(jsonPath("$.data.viewCount").value(1))
            .andExpect(jsonPath("$.data.likeCount").value(0));

        mvc.perform(post("/answer/solutions/" + solutionId + "/like")
                .header("Authorization", "Bearer " + bob))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.liked").value(true))
            .andExpect(jsonPath("$.data.likeCount").value(1));

        mvc.perform(get("/answer/solutions/" + solutionId)
                .header("Authorization", "Bearer " + alice))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.viewCount").value(1))
            .andExpect(jsonPath("$.data.likeCount").value(1));

        mvc.perform(get("/answer/stats")
                .header("Authorization", "Bearer " + alice))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalViews").value(1))
            .andExpect(jsonPath("$.data.totalLikes").value(1));

        mvc.perform(get("/answer/" + problem.getId() + "/solutions")
                .param("keyword", "端点")
                .param("language", "cpp")
                .header("Authorization", "Bearer " + bob))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(get("/answer/" + problem.getId() + "/solutions")
                .param("language", "java")
                .header("Authorization", "Bearer " + bob))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void invalidOrAnonymousPublishIsRejected() throws Exception {
        Problem problem = createProblem("用户题解校验");
        String user = registerAndLogin("solution_invalid", "solution_invalid");

        mvc.perform(post("/answer/" + problem.getId() + "/solutions")
                .contentType(APPLICATION_JSON)
                .content("{\"title\":\"未登录\",\"content\":\"正文\",\"language\":\"cpp\"}"))
            .andExpect(status().isUnauthorized());

        mvc.perform(post("/answer/" + problem.getId() + "/solutions")
                .header("Authorization", "Bearer " + user)
                .contentType(APPLICATION_JSON)
                .content("{\"title\":\"\",\"content\":\"正文\",\"language\":\"cpp\"}"))
            .andExpect(status().isBadRequest());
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
}

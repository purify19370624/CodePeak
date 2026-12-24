package com.codeleap;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.judge.GoJudgeClient;
import com.codeleap.judge.JudgeLanguage;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.support.CapturingEmailSender;
import com.codeleap.user.dto.EmailCodePurpose;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** 草稿、审核验题、发布快照和失败后禁止发布的管理员端到端流程。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ProblemVersionFlowTests.FakeJudgeConfig.class)
class ProblemVersionFlowTests {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired SysUserMapper userMapper;
    @Autowired CapturingEmailSender emailSender;

    @Test
    void validationGateAndImmutablePublishedVersionWorkEndToEnd() throws Exception {
        String admin = adminLogin("version_admin");
        String user = registerAndLogin("version_user");
        long problemId = createDraft(admin, "版本隔离测试");

        mvc.perform(get("/problem/list").header("Authorization", "Bearer " + user)
                .param("keyword", "版本隔离测试"))
            .andExpect(jsonPath("$.data.total").value(0));

        // 没有测试点时必须拒绝验题，并且不能发布。
        String failedWithoutCases = mvc.perform(post("/admin/problems/" + problemId + "/versions")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.validationStatus").value("FAILED"))
            .andExpect(jsonPath("$.data.status").value("CHANGES_REQUESTED"))
            .andReturn().getResponse().getContentAsString();
        long blockedVersion = om.readTree(failedWithoutCases).path("data").path("id").asLong();
        mvc.perform(post("/admin/problems/" + problemId + "/versions/" + blockedVersion + "/publish")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isBadRequest());

        addCase(admin, problemId, "1 2", "3");
        String passed = mvc.perform(post("/admin/problems/" + problemId + "/versions")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("IN_REVIEW"))
            .andExpect(jsonPath("$.data.validationStatus").value("PASSED"))
            .andExpect(jsonPath("$.data.validations.length()").value(5))
            .andReturn().getResponse().getContentAsString();
        long versionId = om.readTree(passed).path("data").path("id").asLong();

        mvc.perform(post("/admin/problems/" + problemId + "/versions/" + versionId + "/publish")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.title").value("版本隔离测试"))
            .andExpect(jsonPath("$.data.versionNo").value(2))
            .andExpect(jsonPath("$.data.hints.length()").value(2))
            .andExpect(jsonPath("$.data.hints[0]").value("先检查输入读取"));
        mvc.perform(get("/admin/problems/" + problemId).header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.hints[0]").value("先检查输入读取"));

        // 改坏草稿中的 C++ 参考解后，新候选版本必须验题失败；线上 v2 保持不变。
        Map<String, Object> broken = problemBody("草稿中的新标题");
        @SuppressWarnings("unchecked")
        Map<String, Object> solutions = new LinkedHashMap<>((Map<String, Object>) broken.get("referenceSolutions"));
        solutions.put("cpp", "INVALID");
        broken.put("referenceSolutions", solutions);
        broken.put("hints", List.of("新提示"));
        mvc.perform(put("/admin/problems/" + problemId).header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content(om.writeValueAsString(broken)))
            .andExpect(status().isOk());

        String rejected = mvc.perform(post("/admin/problems/" + problemId + "/versions")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.validationStatus").value("FAILED"))
            .andExpect(jsonPath("$.data.validations[?(@.language == 'cpp')].status").value("FAILED"))
            .andReturn().getResponse().getContentAsString();
        long rejectedVersion = om.readTree(rejected).path("data").path("id").asLong();
        mvc.perform(post("/admin/problems/" + problemId + "/versions/" + rejectedVersion + "/publish")
                .header("Authorization", "Bearer " + admin))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
            .andExpect(jsonPath("$.data.title").value("版本隔离测试"))
            .andExpect(jsonPath("$.data.hints.length()").value(2));
    }

    private long createDraft(String token, String title) throws Exception {
        String response = mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content(om.writeValueAsString(problemBody(title))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").asLong();
    }

    private Map<String, Object> problemBody(String title) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("difficulty", 1);
        body.put("type", "PROGRAMMING");
        body.put("description", "求两个整数之和");
        body.put("inputDesc", "两个整数");
        body.put("outputDesc", "和");
        body.put("sampleInput", "1 2");
        body.put("sampleOutput", "3");
        body.put("timeLimitMs", 1000);
        body.put("memoryLimitMb", 256);
        body.put("tagIds", List.of());
        body.put("templates", List.of("cpp", "java", "python", "rust", "javascript").stream()
            .map(lang -> Map.of("language", lang, "code", "template" )).toList());
        body.put("referenceAnswer", "读取两个数并输出它们的和");
        body.put("referenceSolutions", new LinkedHashMap<>(Map.of(
            "cpp", "int main(){}", "java", "class Main{}", "python", "print(3)",
            "rust", "fn main(){}", "javascript", "console.log(3)")));
        body.put("hints", new ArrayList<>(List.of("先检查输入读取", "再用样例验证输出")));
        return body;
    }

    private void addCase(String token, long problemId, String input, String output) throws Exception {
        mvc.perform(post("/admin/problems/" + problemId + "/test-cases")
                .header("Authorization", "Bearer " + token).contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("input", input, "output", output))))
            .andExpect(status().isOk());
    }

    private String registerAndLogin(String username) throws Exception {
        String email = username + "@example.com";
        mvc.perform(post("/user/email/code").contentType(APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"purpose\":\"REGISTER\"}".formatted(email)))
           .andExpect(status().isOk());
        String code = emailSender.lastCode(email, EmailCodePurpose.REGISTER);
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"pass1234\",\"email\":\"%s\",\"code\":\"%s\"}"
                    .formatted(username, email, code)))
            .andExpect(status().isOk());
        return login(username, "pass1234");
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
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'ADMIN'",
            admin.getId());
        return login(username, "admin123");
    }

    private String login(String username, String password) throws Exception {
        String response = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").path("token").asText();
    }

    @TestConfiguration
    static class FakeJudgeConfig {
        @Bean
        @Primary
        ValidationJudgeClient validationJudgeClient() {
            return new ValidationJudgeClient();
        }
    }

    static class ValidationJudgeClient extends GoJudgeClient {
        ValidationJudgeClient() {
            super("");
        }

        @Override
        public Result compile(JudgeLanguage language, String code) {
            if (code.contains("INVALID")) {
                return new Result("Nonzero Exit Status", 1, 1_000_000L, 1024L, 1_000_000L,
                    Map.of("stderr", "reference compile failed"), Map.of());
            }
            return new Result("Accepted", 0, 1_000_000L, 1024L, 1_000_000L,
                Map.of(), Map.of("main", "file-1", "Main.jar", "file-jar"));
        }

        @Override
        public List<Result> runBatch(JudgeLanguage language, String fileId, String code,
                                     List<RunSpec> cases, int timeLimitMs, int memoryLimitMb) {
            List<Result> results = new ArrayList<>();
            for (RunSpec item : cases) {
                results.add(new Result("Accepted", 0, 2_000_000L, 2048L, 2_000_000L,
                    Map.of("stdout", item.expectedOutput()), null));
            }
            return results;
        }

        @Override
        public void deleteFile(String fileId) {
        }
    }
}

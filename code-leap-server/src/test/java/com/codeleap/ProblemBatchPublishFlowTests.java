package com.codeleap;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 批量发布自动验题、逐题返回结果，以及公开题号只在首次发布时分配。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ProblemBatchPublishFlowTests.FakeJudgeConfig.class)
class ProblemBatchPublishFlowTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper om;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    SysUserMapper userMapper;

    @Test
    void batchPublishesDraftsAndAssignsConsecutivePublicNumbers() throws Exception {
        String admin = adminLogin("batch-publish-admin-1");
        int publishedBefore = jdbc.queryForObject(
            "SELECT COALESCE(MAX(problem_no), 0) FROM problem WHERE published_version_id IS NOT NULL",
            Integer.class);

        long first = createDraft(admin, "批量发布测试甲");
        long second = createDraft(admin, "批量发布测试乙");
        long third = createDraft(admin, "批量发布测试丙");
        for (long id : List.of(first, second, third)) {
            assertTrue(jdbc.queryForObject(
                "SELECT problem_no FROM problem WHERE id = ?", Integer.class, id) < 0);
            addCase(admin, id, "1 2", "3");
        }

        JsonNode result = batchPublish(admin, List.of(third, first, second));
        assertEquals(3, result.path("publishedCount").asInt());
        assertEquals(0, result.path("skippedCount").asInt());
        assertEquals(0, result.path("failedCount").asInt());
        for (JsonNode item : result.path("results")) {
            assertTrue(item.path("message").asText().contains("已发布"));
        }

        assertEquals(publishedBefore + 1, problemNo(first));
        assertEquals(publishedBefore + 2, problemNo(second));
        assertEquals(publishedBefore + 3, problemNo(third));
        assertTrue(jdbc.queryForObject(
            "SELECT published_version_id FROM problem WHERE id = ?", Long.class, first) != null);

        mvc.perform(get("/problem/list").header("Authorization", "Bearer " + admin)
                .param("keyword", "批量发布测试")
                .param("pageSize", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(3))
            .andExpect(jsonPath("$.data.records[0].title").value("批量发布测试甲"))
            .andExpect(jsonPath("$.data.records[0].problemNo").value(publishedBefore + 1))
            .andExpect(jsonPath("$.data.records[1].title").value("批量发布测试乙"))
            .andExpect(jsonPath("$.data.records[2].title").value("批量发布测试丙"));

        JsonNode repeated = batchPublish(admin, List.of(second, first, third));
        assertEquals(0, repeated.path("publishedCount").asInt());
        assertEquals(3, repeated.path("skippedCount").asInt());
        assertEquals(0, repeated.path("failedCount").asInt());
        assertEquals(publishedBefore + 1, problemNo(first));
    }

    @Test
    void batchPublishKeepsSuccessfulItemsWhenAnotherProblemFailsValidation() throws Exception {
        String admin = adminLogin("batch-publish-admin-2");
        long good = createDraft(admin, "批量发布通过题");
        long bad = createDraft(admin, "批量发布失败题", "INVALID");
        addCase(admin, good, "2 3", "5");
        addCase(admin, bad, "2 3", "5");

        JsonNode result = batchPublish(admin, List.of(good, bad));
        assertEquals(1, result.path("publishedCount").asInt());
        assertEquals(1, result.path("failedCount").asInt());
        assertTrue(problemNo(good) > 0);
        assertTrue(problemNo(bad) < 0);
        assertTrue(jdbc.queryForObject(
            "SELECT published_version_id FROM problem WHERE id = ?", Long.class, bad) == null);
        JsonNode failed = result.path("results").get(1);
        assertEquals(bad, failed.path("problemId").asLong());
        assertTrue(failed.path("message").asText().contains("验题未通过")
            || failed.path("message").asText().contains("编译失败"));
    }

    @Test
    void batchPublishRejectsEmptySelectionAndRequiresAdmin() throws Exception {
        String admin = adminLogin("batch-publish-admin-4");
        mvc.perform(post("/admin/problems/batch-publish")
                .header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON)
                .content("{\"problemIds\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("请选择要发布的题目")));
        mvc.perform(post("/admin/problems/batch-publish")
                .contentType(APPLICATION_JSON)
                .content("{\"problemIds\":[1]}"))
            .andExpect(status().isUnauthorized());
    }

    private JsonNode batchPublish(String token, List<Long> ids) throws Exception {
        String response = mvc.perform(post("/admin/problems/batch-publish")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("problemIds", ids))))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data");
    }

    private int problemNo(long problemId) {
        return jdbc.queryForObject("SELECT problem_no FROM problem WHERE id = ?", Integer.class, problemId);
    }

    private long createDraft(String token, String title) throws Exception {
        return createDraft(token, title, "int main(){return 0;}");
    }

    private long createDraft(String token, String title, String cppSolution) throws Exception {
        Map<String, Object> body = problemBody(title);
        @SuppressWarnings("unchecked")
        Map<String, Object> solutions = new LinkedHashMap<>((Map<String, Object>) body.get("referenceSolutions"));
        solutions.put("cpp", cppSolution);
        body.put("referenceSolutions", solutions);
        String response = mvc.perform(post("/admin/problems")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(body)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").asLong();
    }

    private Map<String, Object> problemBody(String title) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("difficulty", 1);
        body.put("type", "PROGRAMMING");
        body.put("skillCategory", "ALGORITHM");
        body.put("description", "求两个整数之和");
        body.put("inputDesc", "两个整数");
        body.put("outputDesc", "和");
        body.put("sampleInput", "1 2");
        body.put("sampleOutput", "3");
        body.put("timeLimitMs", 1000);
        body.put("memoryLimitMb", 256);
        body.put("tagIds", List.of());
        body.put("templates", List.of("cpp", "java", "python", "rust", "javascript").stream()
            .map(lang -> Map.of("language", lang, "code", "template")).toList());
        body.put("referenceAnswer", "读取两个数并输出它们的和");
        body.put("referenceSolutions", new LinkedHashMap<>(Map.of(
            "cpp", "int main(){return 0;}",
            "java", "class Main{}",
            "python", "print(3)",
            "rust", "fn main(){}",
            "javascript", "console.log(3);")));
        body.put("hints", new ArrayList<>(List.of("先读取输入")));
        return body;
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

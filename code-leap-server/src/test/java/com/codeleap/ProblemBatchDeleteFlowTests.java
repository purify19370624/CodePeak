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

import com.codeleap.support.ProblemVersionTestSupport;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** 管理员批量逻辑删除题目，已发布题目同时下架并保留历史版本。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProblemBatchDeleteFlowTests {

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
    void batchDeletesDraftsAndPublishedProblemsAndReportsMissingIds() throws Exception {
        String admin = adminLogin("batch-delete-admin-1");
        long draftOne = createDraft(admin, "批量删除测试草稿一");
        long draftTwo = createDraft(admin, "批量删除测试保留草稿");
        long published = createDraft(admin, "批量删除测试已发布");
        long versionId = ProblemVersionTestSupport.publishCurrent(jdbc, published);

        JsonNode result = batchDelete(admin, List.of(published, draftOne, 99999999L));
        assertEquals(2, result.path("deletedCount").asInt());
        assertEquals(1, result.path("failedCount").asInt());
        assertEquals(3, result.path("results").size());

        assertEquals(1, jdbc.queryForObject(
            "SELECT deleted FROM problem WHERE id = ?", Integer.class, draftOne));
        assertEquals(1, jdbc.queryForObject(
            "SELECT deleted FROM problem WHERE id = ?", Integer.class, published));
        assertEquals(0, jdbc.queryForObject(
            "SELECT deleted FROM problem WHERE id = ?", Integer.class, draftTwo));
        assertEquals("RETIRED", jdbc.queryForObject(
            "SELECT status FROM problem_version WHERE id = ?", String.class, versionId));

        mvc.perform(get("/admin/problems")
                .header("Authorization", "Bearer " + admin)
                .param("keyword", "批量删除测试"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(1))
            .andExpect(jsonPath("$.data.records[0].id").value(draftTwo));
        mvc.perform(get("/admin/problems")
                .header("Authorization", "Bearer " + admin)
                .param("keyword", "批量删除测试已发布"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void batchDeleteValidatesSelectionAndPermissions() throws Exception {
        String admin = adminLogin("batch-delete-admin-2");
        mvc.perform(post("/admin/problems/batch-delete")
                .header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON)
                .content("{\"problemIds\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("请选择要删除的题目")));
        mvc.perform(post("/admin/problems/batch-delete")
                .contentType(APPLICATION_JSON)
                .content("{\"problemIds\":[1]}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void deletingPublishedProblemCompactsNumbersAndResetsSequence() throws Exception {
        String admin = adminLogin("batch-delete-admin-numbers");
        long first = createDraft(admin, "numbering-first");
        long removed = createDraft(admin, "numbering-removed");
        long last = createDraft(admin, "numbering-last");
        ProblemVersionTestSupport.publishCurrent(jdbc, first);
        ProblemVersionTestSupport.publishCurrent(jdbc, removed);
        ProblemVersionTestSupport.publishCurrent(jdbc, last);

        batchDelete(admin, List.of(removed));

        assertTrue(jdbc.queryForObject(
            "SELECT problem_no FROM problem WHERE id = ?", Integer.class, removed) < 0);
        int active = jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem WHERE deleted = 0 AND published_version_id IS NOT NULL",
            Integer.class);
        assertEquals(active, jdbc.queryForObject(
            "SELECT MAX(problem_no) FROM problem WHERE deleted = 0 AND published_version_id IS NOT NULL",
            Integer.class));
        assertEquals(active, jdbc.queryForObject(
            "SELECT COUNT(DISTINCT problem_no) FROM problem "
                + "WHERE deleted = 0 AND published_version_id IS NOT NULL",
            Integer.class));
        assertEquals(1, jdbc.queryForObject(
            "SELECT MIN(problem_no) FROM problem WHERE deleted = 0 AND published_version_id IS NOT NULL",
            Integer.class));
        assertEquals(active + 1L, jdbc.queryForObject(
            "SELECT next_value FROM problem_number_sequence WHERE sequence_name = 'problem_no'",
            Long.class));
    }

    private JsonNode batchDelete(String token, List<Long> ids) throws Exception {
        String response = mvc.perform(post("/admin/problems/batch-delete")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("problemIds", ids))))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data");
    }

    private long createDraft(String token, String title) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("difficulty", 1);
        body.put("type", "PROGRAMMING");
        body.put("skillCategory", "ALGORITHM");
        body.put("description", "批量删除测试题面");
        body.put("timeLimitMs", 1000);
        body.put("memoryLimitMb", 256);
        body.put("tagIds", List.of());
        body.put("templates", List.of("cpp", "java", "python", "rust", "javascript").stream()
            .map(language -> Map.of("language", language, "code", "template")).toList());
        body.put("referenceAnswer", "参考思路");
        body.put("referenceSolutions", new LinkedHashMap<>(Map.of(
            "cpp", "int main(){}",
            "java", "class Main{}",
            "python", "print(0)",
            "rust", "fn main(){}",
            "javascript", "console.log(0);")));
        body.put("hints", new ArrayList<>(List.of("提示")));
        String response = mvc.perform(post("/admin/problems")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(om.writeValueAsString(body)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return om.readTree(response).path("data").asLong();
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
}

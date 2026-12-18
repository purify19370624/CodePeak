package com.codeleap;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.user.entity.SysUser;
import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.support.ProblemVersionTestSupport;
import com.codeleap.support.CapturingEmailSender;
import com.codeleap.user.dto.EmailCodePurpose;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** 管理员发题、普通用户浏览、知识点绑定、隐藏用例的端到端用例。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProblemFlowTests {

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
    @Autowired
    CapturingEmailSender emailSender;

    @Test
    void adminPublishesProblemAndUserBrowsesIt() throws Exception {
        String admin = adminLogin("probadmin1");
        long dpTag = createTag(admin, "动态规划", "dp");
        long greedyTag = createTag(admin, "贪心", null);
        long problemId = createProblem(admin, "两数之和", 2, dpTag);

        mvc.perform(get("/admin/problems/" + problemId + "/answer")
                .header("Authorization", "Bearer " + admin))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.content").value("参考思路：直接相加。\n参考代码：cin >> a >> b; cout << a + b;"))
           .andExpect(jsonPath("$.data.solutions.cpp").value("return a + b;"));

        String user = registerAndLogin("probuser1", "probuser1");
        // 新建只产生工作草稿，未发布前不会进入公开题库。
        mvc.perform(get("/problem/list").header("Authorization", "Bearer " + user)
                .param("keyword", "两数之和"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
           .andExpect(status().isNotFound());

        // 知识点字典对所有登录用户可读。
        mvc.perform(get("/problem/tags").header("Authorization", "Bearer " + user))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data[*].name").value(hasItem("动态规划")))
           .andExpect(jsonPath("$.data[*].name").value(hasItem("贪心")));

        mvc.perform(get("/admin/problems/" + problemId + "/test-cases")
                .header("Authorization", "Bearer " + user))
           .andExpect(status().isForbidden());

        addCase(admin, problemId, "1 2", "3");
        int imported = importCases(admin, problemId, "4 5\n---\n9\n===\n7 8\n---\n15");
        org.junit.jupiter.api.Assertions.assertEquals(2, imported);

        String cases = mvc.perform(get("/admin/problems/" + problemId + "/test-cases")
                .header("Authorization", "Bearer " + admin))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.length()").value(3))
           .andExpect(jsonPath("$.data[1].input").value("4 5"))
           .andExpect(jsonPath("$.data[2].output").value("15"))
           .andReturn().getResponse().getContentAsString();
        long secondCaseId = om.readTree(cases).path("data").path(1).path("id").asLong();

        mvc.perform(put("/admin/problems/" + problemId + "/test-cases/" + secondCaseId)
                .header("Authorization", "Bearer " + admin).contentType(APPLICATION_JSON)
                .content("{\"input\":\"4 5\",\"output\":\"10\"}"))
           .andExpect(status().isOk());
        mvc.perform(delete("/admin/problems/" + problemId + "/test-cases/" + secondCaseId)
                .header("Authorization", "Bearer " + admin))
           .andExpect(status().isOk());

        ProblemVersionTestSupport.publishCurrent(jdbc, problemId);

        mvc.perform(get("/problem/list").header("Authorization", "Bearer " + user)
                .param("keyword", "两数之和")
                .param("difficulty", "2")
                .param("tagId", String.valueOf(dpTag))
                .param("type", "PROGRAMMING"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.total").value(1))
           .andExpect(jsonPath("$.data.records[0].id").value(problemId))
           .andExpect(jsonPath("$.data.records[0].tags[0].name").value("动态规划"));

        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.title").value("两数之和"))
           .andExpect(jsonPath("$.data.difficulty").value(2))
           .andExpect(jsonPath("$.data.inputDesc").value("两个整数 a b"))
           .andExpect(jsonPath("$.data.sampleOutput").value("3"))
           .andExpect(jsonPath("$.data.timeComplexity").value("O(n)"))
           .andExpect(jsonPath("$.data.spaceComplexity").value("O(1)"))
           .andExpect(jsonPath("$.data.tags[0].name").value("动态规划"))
           .andExpect(jsonPath("$.data.templates[0].language").value("cpp"))
           .andExpect(jsonPath("$.data.templates.length()").value(5))
           .andExpect(jsonPath("$.data.testCases").doesNotExist());

        mvc.perform(get("/problem/" + problemId + "/test-cases")
                .header("Authorization", "Bearer " + user))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.length()").value(2))
           .andExpect(jsonPath("$.data[0].input").value("1 2"))
           .andExpect(jsonPath("$.data[1].input").value("7 8"))
           .andExpect(jsonPath("$.data[1].output").value("15"));

        updateProblem(admin, problemId, "两数之和（改）", 3, greedyTag);
        // 草稿修改不会改变已经发布的 v1。
        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.title").value("两数之和"))
           .andExpect(jsonPath("$.data.difficulty").value(2));

        ProblemVersionTestSupport.publishCurrent(jdbc, problemId);
        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
           .andExpect(jsonPath("$.data.title").value("两数之和（改）"))
           .andExpect(jsonPath("$.data.difficulty").value(3))
           .andExpect(jsonPath("$.data.tags[0].name").value("贪心"))
           .andExpect(jsonPath("$.data.description").value(nullValue()))
           .andExpect(jsonPath("$.data.sampleInput").value(nullValue()));
        mvc.perform(get("/problem/list").header("Authorization", "Bearer " + user)
                .param("keyword", "两数之和（改）").param("tagId", String.valueOf(dpTag)))
           .andExpect(jsonPath("$.data.total").value(0));

        // 删题后列表和详情都查不到
        mvc.perform(delete("/admin/problems/" + problemId).header("Authorization", "Bearer " + admin))
           .andExpect(status().isOk());
        mvc.perform(get("/problem/" + problemId).header("Authorization", "Bearer " + user))
           .andExpect(status().isNotFound());
        mvc.perform(get("/problem/list").header("Authorization", "Bearer " + user)
                .param("keyword", "两数之和"))
           .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void validatesProblemInputAndPermissions() throws Exception {
        String admin = adminLogin("probadmin2");
        String user = registerAndLogin("probuser2", "probuser2");
        long tagId = createTag(admin, "图论", null);

        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content(json(problemBody("坏题型", 1, tagId, "ESSAY"))))
           .andExpect(status().isBadRequest());
        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content("{\"difficulty\":1,\"type\":\"PROGRAMMING\"}"))
           .andExpect(status().isBadRequest());
        Map<String, Object> noAnswer = problemBody("缺少答案", 1, tagId, "PROGRAMMING");
        noAnswer.remove("referenceAnswer");
        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content(json(noAnswer)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("参考答案不能为空")));
        Map<String, Object> missingTemplates = problemBody("模板不完整", 1, tagId, "PROGRAMMING");
        missingTemplates.put("templates", List.of(Map.of("language", "cpp", "code", "int main(){}")));
        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content(json(missingTemplates)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("缺少：java、python、rust、javascript")));
        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content(json(problemBody("标签不存在", 1, 999999L, "PROGRAMMING"))))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("知识点标签不存在"));

        Map<String, Object> duplicated = problemBody("模板重复", 1, tagId, "PROGRAMMING");
        duplicated.put("templates", List.of(
            Map.of("language", "cpp", "code", "a"),
            Map.of("language", "CPP", "code", "b")));
        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content(json(duplicated)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("代码模板语言重复：CPP"));

        // 普通用户不能发题
        mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + user)
                .contentType(APPLICATION_JSON).content(json(problemBody("越权", 1, tagId, "PROGRAMMING"))))
           .andExpect(status().isForbidden());

        long problemId = createProblem(admin, "导入格式测试", 1, tagId);
        mvc.perform(post("/admin/problems/" + problemId + "/test-cases/import")
                .header("Authorization", "Bearer " + admin).contentType(APPLICATION_JSON)
                .content("{\"text\":\"1 2\\n3\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("批量导入格式错误：用例之间用 === 分隔，输入和输出之间用 --- 分隔"));
        mvc.perform(post("/admin/problems/" + problemId + "/test-cases/import")
                .header("Authorization", "Bearer " + admin).contentType(APPLICATION_JSON)
                .content("{\"text\":\"\"}"))
           .andExpect(status().isBadRequest());
    }

    @Test
    void managesKnowledgeTags() throws Exception {
        String admin = adminLogin("probadmin3");
        long tagId = createTag(admin, "二分查找", "binary search");

        mvc.perform(put("/admin/tags/" + tagId).header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content("{\"name\":\"二分\",\"description\":\"二分说明\"}"))
           .andExpect(status().isOk());
        mvc.perform(get("/problem/tags").header("Authorization", "Bearer " + admin))
           .andExpect(jsonPath("$.data[*].name").value(hasItem("二分")))
           .andExpect(jsonPath("$.data[*].description").value(hasItem("二分说明")));

        // 重名拒绝
        long otherTag = createTag(admin, "前缀和", null);
        mvc.perform(put("/admin/tags/" + otherTag).header("Authorization", "Bearer " + admin)
                .contentType(APPLICATION_JSON).content("{\"name\":\"二分\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("知识点已存在"));

        mvc.perform(delete("/admin/tags/" + tagId).header("Authorization", "Bearer " + admin))
           .andExpect(status().isOk());
        mvc.perform(get("/problem/tags").header("Authorization", "Bearer " + admin))
           .andExpect(jsonPath("$.data[?(@.id == " + tagId + ")]").isEmpty());
    }

    private Map<String, Object> problemBody(String title, int difficulty, long tagId, String type) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("difficulty", difficulty);
        body.put("type", type);
        body.put("description", "给定两个整数，求和。");
        body.put("inputDesc", "两个整数 a b");
        body.put("outputDesc", "a+b");
        body.put("sampleInput", "1 2");
        body.put("sampleOutput", "3");
        body.put("timeComplexity", "O(n)");
        body.put("spaceComplexity", "O(1)");
        body.put("tagIds", List.of(tagId));
        body.put("templates", List.of(
            Map.of("language", "cpp", "code", "#include <iostream>"),
            Map.of("language", "java", "code", "public class Main {}"),
            Map.of("language", "python", "code", "# Python"),
            Map.of("language", "rust", "code", "fn main() {}"),
            Map.of("language", "javascript", "code", "// JavaScript")));
        body.put("referenceAnswer", "参考思路：直接相加。\n参考代码：cin >> a >> b; cout << a + b;");
        body.put("referenceSolutions", Map.of(
            "cpp", "return a + b;", "java", "return a + b;", "python", "return a + b",
            "rust", "a + b", "javascript", "return a + b;"));
        return body;
    }

    private long createProblem(String token, String title, int difficulty, long tagId) throws Exception {
        String body = mvc.perform(post("/admin/problems").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content(json(problemBody(title, difficulty, tagId, "PROGRAMMING"))))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").asLong();
    }

    private void updateProblem(String token, long id, String title, int difficulty, long tagId) throws Exception {
        Map<String, Object> body = problemBody(title, difficulty, tagId, "PROGRAMMING");
        // 验证 PUT 清空文本字段：空串应该落成 NULL，而不是被 updateById 跳过
        body.put("description", "");
        body.put("sampleInput", "");
        body.put("sampleOutput", "");
        mvc.perform(put("/admin/problems/" + id).header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content(json(body)))
           .andExpect(status().isOk());
    }

    private long createTag(String token, String name, String description) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("description", description);
        String res = mvc.perform(post("/admin/tags").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content(json(body)))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(res).path("data").asLong();
    }

    private void addCase(String token, long problemId, String input, String output) throws Exception {
        mvc.perform(post("/admin/problems/" + problemId + "/test-cases")
                .header("Authorization", "Bearer " + token).contentType(APPLICATION_JSON)
                .content(json(Map.of("input", input, "output", output))))
           .andExpect(status().isOk());
    }

    private int importCases(String token, long problemId, String text) throws Exception {
        String res = mvc.perform(post("/admin/problems/" + problemId + "/test-cases/import")
                .header("Authorization", "Bearer " + token).contentType(APPLICATION_JSON)
                .content(json(Map.of("text", text))))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(res).path("data").asInt();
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
        return login(username, password);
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
        return login(username, "admin123");
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("token").asText();
    }

    private String json(Object value) {
        return om.writeValueAsString(value);
    }
}

package com.codeleap;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.user.entity.SysUser;
import com.codeleap.user.dto.EmailCodePurpose;
import com.codeleap.support.CapturingEmailSender;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

/** 注册、登录、改资料改密码、管理员隔离的端到端用例。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowTests {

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

    @BeforeEach
    void clearCapturedEmail() {
        emailSender.clear();
    }

    @Test
    void registerLoginChangePasswordInvalidatesOldToken() throws Exception {
        long id = register("alice", "alice123");
        String token = login("alice", "alice123");

        mvc.perform(get("/user/me").header("Authorization", "Bearer " + token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.id").value(id))
           .andExpect(jsonPath("$.data.username").value("alice"))
           .andExpect(jsonPath("$.data.roles[0]").value("USER"))
           .andExpect(jsonPath("$.data.password").doesNotExist());

        // 普通用户碰管理员接口 → 403
        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + token))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value(403));

        // 没带 token → 401
        mvc.perform(get("/user/me"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value(401));

        // 改资料
        mvc.perform(put("/user/profile").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"nickname\":\"爱丽丝\",\"email\":\"alice@example.com\",\"gender\":2}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.nickname").value("爱丽丝"))
           .andExpect(jsonPath("$.data.email").value("alice@example.com"));

        // 原密码错 → 400；改密码成功后旧 token 失效
        mvc.perform(put("/user/password").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"oldPassword\":\"wrong\",\"newPassword\":\"alice456\"}"))
           .andExpect(status().isBadRequest());
        mvc.perform(put("/user/password").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"oldPassword\":\"alice123\",\"newPassword\":\"alice456\"}"))
           .andExpect(status().isOk());
        mvc.perform(get("/user/me").header("Authorization", "Bearer " + token))
           .andExpect(status().isUnauthorized());

        login("alice", "alice456");
    }

    @Test
    void duplicateRegistrationAndBadCredentialsAreRejected() throws Exception {
        register("bob", "bob12345");
        String duplicateCode = sendCode("bob-duplicate@example.com", EmailCodePurpose.REGISTER);
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"bob\",\"password\":\"bob12345\",\"email\":\"bob-duplicate@example.com\",\"code\":\"%s\"}"
                    .formatted(duplicateCode)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("用户名已存在"));
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"bob\",\"password\":\"nope\"}"))
           .andExpect(status().isUnauthorized());
        // 密码太短 → 参数校验 400
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"carol\",\"password\":\"123\",\"email\":\"carol@example.com\",\"code\":\"123456\"}"))
           .andExpect(status().isBadRequest());
    }

    @Test
    void registrationRequiresEmailCodeAndEmailCanLoginWithPasswordOrCode() throws Exception {
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"emailuser\",\"password\":\"email123\",\"email\":\"emailuser@example.com\"}"))
           .andExpect(status().isBadRequest());

        register("emailuser", "email123");
        String passwordToken = om.readTree(mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"emailuser@example.com\",\"password\":\"email123\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString()).path("data").path("token").asText();
        mvc.perform(get("/user/me").header("Authorization", "Bearer " + passwordToken))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.email").value("emailuser@example.com"));

        String code = sendCode("emailuser@example.com", EmailCodePurpose.LOGIN);
        String codeLoginBody = "{\"email\":\"emailuser@example.com\",\"code\":\"%s\"}".formatted(code);
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON).content(codeLoginBody))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.token").isNotEmpty());
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON).content(codeLoginBody))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void emailCodeCanResetPasswordAndRevokesExistingSessions() throws Exception {
        register("resetuser", "reset123");
        String oldToken = login("resetuser", "reset123");
        String code = sendCode("resetuser@example.com", EmailCodePurpose.RESET_PASSWORD);

        mvc.perform(post("/user/password/reset").contentType(APPLICATION_JSON)
                .content("{\"email\":\"resetuser@example.com\",\"code\":\"%s\",\"newPassword\":\"reset456\"}"
                    .formatted(code)))
           .andExpect(status().isOk());

        mvc.perform(get("/user/me").header("Authorization", "Bearer " + oldToken))
           .andExpect(status().isUnauthorized());
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"resetuser\",\"password\":\"reset123\"}"))
           .andExpect(status().isUnauthorized());
        login("resetuser", "reset456");
    }

    @Test
    void repeatedBadLoginsAreThrottled() throws Exception {
        register("ratelimit", "correct123");
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                    .content("{\"username\":\"ratelimit\",\"password\":\"wrong\"}"))
               .andExpect(status().isUnauthorized());
        }

        mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"ratelimit\",\"password\":\"correct123\"}"))
           .andExpect(status().isTooManyRequests())
           .andExpect(jsonPath("$.code").value(429));
    }

    @Test
    void submissionHistoryEndpointReturnsOnlyCurrentUsersRecordsWithoutSource() throws Exception {
        long userId = register("historyuser", "history123");
        String token = login("historyuser", "history123");
        jdbc.update("INSERT INTO judge_submission "
                + "(user_id, problem_id, language, code, status, time_used_ms, memory_used_kb) "
                + "VALUES (?, 789, 'cpp', 'private-source', 'AC', 12, 256)", userId);

        mvc.perform(get("/judge/history").header("Authorization", "Bearer " + token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.total").value(1))
           .andExpect(jsonPath("$.data.records[0].problemId").value(789))
           .andExpect(jsonPath("$.data.records[0].code").doesNotExist());
    }

    @Test
    void refreshCookieRotatesAndLogoutRevokesSession() throws Exception {
        register("sessionuser", "session123");
        var loginResult = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"sessionuser\",\"password\":\"session123\"}"))
            .andExpect(status().isOk())
            .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("HttpOnly")))
            .andReturn();
        String firstCookie = cookieFrom(loginResult.getResponse().getHeader("Set-Cookie"));

        var refreshResult = mvc.perform(post("/user/refresh")
                .cookie(new jakarta.servlet.http.Cookie("codeleap_refresh", firstCookie)))
            .andExpect(status().isOk())
            .andReturn();
        String rotatedCookie = cookieFrom(refreshResult.getResponse().getHeader("Set-Cookie"));
        String token = om.readTree(refreshResult.getResponse().getContentAsString())
            .path("data").path("token").asText();

        mvc.perform(post("/user/refresh")
                .cookie(new jakarta.servlet.http.Cookie("codeleap_refresh", firstCookie)))
           .andExpect(status().isUnauthorized());
        mvc.perform(post("/user/logout")
                .cookie(new jakarta.servlet.http.Cookie("codeleap_refresh", rotatedCookie)))
           .andExpect(status().isOk());
        mvc.perform(get("/user/me").header("Authorization", "Bearer " + token))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void adminDisablesUserAndGrantsRoleImmediately() throws Exception {
        long userId = register("dave", "dave1234");
        String userToken = login("dave", "dave1234");
        long adminId = insertAdmin("rootadmin", "root1234");
        String adminToken = login("rootadmin", "root1234");

        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + adminToken).param("pageSize", "50"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.records[0].password").doesNotExist());

        // 禁用后，已签发的 token 立刻不管用，登录也被拒
        mvc.perform(put("/admin/users/" + userId + "/status").param("status", "1")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isOk());
        mvc.perform(get("/user/me").header("Authorization", "Bearer " + userToken))
           .andExpect(status().isUnauthorized());
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"dave\",\"password\":\"dave1234\"}"))
           .andExpect(status().isForbidden());

        // 启用并授予 ADMIN 后，禁用时撤销的旧会话仍不能恢复
        mvc.perform(put("/admin/users/" + userId + "/status").param("status", "0")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isOk());
        mvc.perform(put("/admin/users/" + userId + "/roles").contentType(APPLICATION_JSON)
                .header("Authorization", "Bearer " + adminToken)
                .content("{\"roleCodes\":[\"USER\",\"ADMIN\"]}"))
           .andExpect(status().isOk());
        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + userToken))
           .andExpect(status().isUnauthorized());
        String freshToken = login("dave", "dave1234");
        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + freshToken))
           .andExpect(status().isOk());

        // 管理员不能禁用自己
        mvc.perform(put("/admin/users/" + adminId + "/status").param("status", "1")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能禁用自己"));
    }

    private long register(String username, String password) throws Exception {
        String email = username + "@example.com";
        String code = sendCode(email, EmailCodePurpose.REGISTER);
        String body = mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\",\"email\":\"%s\",\"code\":\"%s\"}"
                    .formatted(username, password, email, code)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.password").doesNotExist())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("id").asLong();
    }

    private String sendCode(String email, EmailCodePurpose purpose) throws Exception {
        mvc.perform(post("/user/email/code").contentType(APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"purpose\":\"%s\"}".formatted(email, purpose.name())))
           .andExpect(status().isOk());
        return emailSender.lastCode(email, purpose);
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("token").asText();
    }

    private static String cookieFrom(String setCookie) {
        int semicolon = setCookie.indexOf(';');
        String pair = semicolon < 0 ? setCookie : setCookie.substring(0, semicolon);
        return pair.substring(pair.indexOf('=') + 1);
    }

    private long insertAdmin(String username, String password) {
        SysUser admin = new SysUser();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setNickname(username);
        admin.setStatus(0);
        admin.setGender(0);
        admin.setDeleted(0);
        userMapper.insertSelective(admin);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) "
            + "SELECT ?, id FROM sys_role WHERE role_code = 'ADMIN'", admin.getId());
        return admin.getId();
    }
}

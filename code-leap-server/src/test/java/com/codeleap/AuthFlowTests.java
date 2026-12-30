package com.codeleap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.Instant;
import java.util.UUID;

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
                .content("{\"nickname\":\"爱丽丝\",\"signature\":\"把每道题写扎实\",\"location\":\"上海\",\"birthday\":\"2000-01-02\",\"workExperience\":\"后端开发\",\"educationExperience\":\"计算机科学\",\"skillTags\":\"C++、Java\",\"email\":\"alice@example.com\",\"gender\":2}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.nickname").value("爱丽丝"))
           .andExpect(jsonPath("$.data.signature").value("把每道题写扎实"))
           .andExpect(jsonPath("$.data.location").value("上海"))
           .andExpect(jsonPath("$.data.birthday").value("2000-01-02"))
           .andExpect(jsonPath("$.data.workExperience").value("后端开发"))
           .andExpect(jsonPath("$.data.educationExperience").value("计算机科学"))
           .andExpect(jsonPath("$.data.skillTags").value("C++、Java"))
           .andExpect(jsonPath("$.data.email").value("alice@example.com"));

        // 修改密码必须使用当前绑定邮箱的 CHANGE_PASSWORD 验证码。
        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"email\":\"alice@example.com\",\"purpose\":\"CHANGE_PASSWORD\","
                    + "\"oldPassword\":\"wrong\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("原密码不正确"));
        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"email\":\"alice@example.com\",\"purpose\":\"CHANGE_PASSWORD\","
                    + "\"oldPassword\":\"alice123\"}"))
           .andExpect(status().isOk());
        String changeCode = emailSender.lastCode("alice@example.com", EmailCodePurpose.CHANGE_PASSWORD);

        // 登录验证码不能跨用途修改密码。
        String loginCode = sendCode("alice@example.com", EmailCodePurpose.LOGIN);
        mvc.perform(put("/user/password").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"oldPassword\":\"alice123\",\"newPassword\":\"alice456\",\"code\":\"%s\"}"
                    .formatted(loginCode)))
           .andExpect(status().isBadRequest());

        // 原密码错 → 400；原密码检查失败不会消耗验证码。
        mvc.perform(put("/user/password").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"oldPassword\":\"wrong\",\"newPassword\":\"alice456\"}"))
           .andExpect(status().isBadRequest());
        mvc.perform(put("/user/password").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"oldPassword\":\"wrong\",\"newPassword\":\"alice456\",\"code\":\"%s\"}"
                    .formatted(changeCode)))
           .andExpect(status().isBadRequest());
        mvc.perform(put("/user/password").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"oldPassword\":\"alice123\",\"newPassword\":\"alice456\",\"code\":\"%s\"}"
                    .formatted(changeCode)))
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
    void changePasswordCodeRequiresCurrentUserAndCurrentBoundEmail() throws Exception {
        register("securepassword", "secure123");
        String token = login("securepassword", "secure123");

        mvc.perform(post("/user/email/code").contentType(APPLICATION_JSON)
                .content("{\"email\":\"securepassword@example.com\","
                    + "\"purpose\":\"CHANGE_PASSWORD\"}"))
           .andExpect(status().isUnauthorized());

        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"email\":\"someone-else@example.com\","
                    + "\"purpose\":\"CHANGE_PASSWORD\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("验证码邮箱必须与当前账号绑定邮箱一致"));
    }

    @Test
    void changeEmailRequiresBothMailboxesAndRejectsRegisteredAddress() throws Exception {
        register("emailchange", "change123");
        register("occupied", "occupied123");
        String token = login("emailchange", "change123");
        String currentEmail = "emailchange@example.com";

        // 普通资料接口不能绕过验证直接修改登录邮箱。
        mvc.perform(put("/user/profile").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"nickname\":\"new-name\",\"email\":\"bypass@example.com\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.username").value("emailchange"))
           .andExpect(jsonPath("$.data.email").value(currentEmail));

        mvc.perform(post("/user/email/code").contentType(APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"purpose\":\"CHANGE_EMAIL\"}".formatted(currentEmail)))
           .andExpect(status().isUnauthorized());

        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"purpose\":\"CHANGE_EMAIL\"}".formatted(currentEmail)))
           .andExpect(status().isOk());
        String currentCode = emailSender.lastCode(currentEmail, EmailCodePurpose.CHANGE_EMAIL);

        // 原邮箱验证码通过前，不能向新邮箱发送验证码。
        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"email\":\"new-address@example.com\",\"purpose\":\"CHANGE_EMAIL\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("请先验证原邮箱"));

        mvc.perform(post("/user/email/change/verify").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"code\":\"000000\"}"))
           .andExpect(status().isBadRequest());

        String verifyBody = mvc.perform(post("/user/email/change/verify")
                .header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON).content("{\"code\":\"%s\"}".formatted(currentCode)))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        String ticket = om.readTree(verifyBody).path("data").path("ticket").asText();

        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"email\":\"occupied@example.com\",\"purpose\":\"CHANGE_EMAIL\","
                    + "\"changeToken\":\"%s\"}".formatted(ticket)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("该邮箱已注册"));

        String newEmail = "new-address@example.com";
        mvc.perform(post("/user/email/code").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content(("{\"email\":\"%s\",\"purpose\":\"CHANGE_EMAIL\","
                    + "\"changeToken\":\"%s\"}").formatted(newEmail, ticket)))
           .andExpect(status().isOk());
        String newCode = emailSender.lastCode(newEmail, EmailCodePurpose.CHANGE_EMAIL);

        mvc.perform(put("/user/email").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"ticket\":\"%s\",\"newEmail\":\"%s\",\"code\":\"000000\"}"
                    .formatted(ticket, newEmail)))
           .andExpect(status().isBadRequest());

        mvc.perform(put("/user/email").header("Authorization", "Bearer " + token)
                .contentType(APPLICATION_JSON)
                .content("{\"ticket\":\"%s\",\"newEmail\":\"%s\",\"code\":\"%s\"}"
                    .formatted(ticket, newEmail, newCode)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.email").value(newEmail));

        login(newEmail, "change123");
    }

    @Test
    void activityHeatmapListsRegistrationYearAndEveryLaterYear() throws Exception {
        long userId = register("yearhistory", "year12345");
        int currentYear = LocalDate.now(ZoneId.of("Asia/Shanghai")).getYear();
        int previousYear = currentYear - 1;
        jdbc.update("UPDATE sys_user SET create_time = ? WHERE id = ?",
            LocalDateTime.of(previousYear, 1, 1, 12, 0), userId);
        insertSubmission(userId, LocalDateTime.of(currentYear, 1, 2, 12, 0));
        String token = login("yearhistory", "year12345");

        mvc.perform(get("/activity/heatmap").header("Authorization", "Bearer " + token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.year").value(currentYear))
           .andExpect(jsonPath("$.data.availableYears[0]").value(currentYear))
           .andExpect(jsonPath("$.data.availableYears[1]").value(previousYear))
           .andExpect(jsonPath("$.data.availableYears.length()").value(2));

        mvc.perform(get("/activity/heatmap").param("year", String.valueOf(previousYear))
                .header("Authorization", "Bearer " + token))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.year").value(previousYear))
           .andExpect(jsonPath("$.data.startDate").value(previousYear + "-01-01"))
           .andExpect(jsonPath("$.data.endDate").value(previousYear + "-12-31"))
           .andExpect(jsonPath("$.data.totalSubmissions").value(0));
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
            .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=86400")))
            .andReturn();
        String firstCookie = cookieFrom(loginResult.getResponse().getHeader("Set-Cookie"));

        var refreshResult = mvc.perform(post("/user/refresh")
                .cookie(new jakarta.servlet.http.Cookie("codeleap_refresh", firstCookie)))
            .andExpect(status().isOk())
            .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=86400")))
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
        long otherAdminId = insertAdmin("peeradmin", "peer1234");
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

        // 启用后普通用户仍不能获得管理员权限，也不给其他账号授予 ADMIN。
        mvc.perform(put("/admin/users/" + userId + "/status").param("status", "0")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isOk());
        mvc.perform(put("/admin/users/" + userId + "/roles").contentType(APPLICATION_JSON)
                .header("Authorization", "Bearer " + adminToken)
                .content("{\"roleCodes\":[\"USER\",\"ADMIN\"]}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能给其他用户分配管理员角色"));
        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + userToken))
           .andExpect(status().isUnauthorized());
        String freshToken = login("dave", "dave1234");
        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + freshToken))
           .andExpect(status().isForbidden());

        // 管理员不能禁用自己
        mvc.perform(put("/admin/users/" + adminId + "/status").param("status", "1")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能禁用自己"));
        mvc.perform(put("/admin/users/" + otherAdminId + "/status").param("status", "1")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能修改管理员账号状态"));
        assertThat(jdbc.queryForObject("SELECT status FROM sys_user WHERE id = ?",
            Integer.class, otherAdminId)).isZero();
    }

    @Test
    void runtimeMonitorIsAdminOnlyAndDegradesPerComponent() throws Exception {
        register("monitoruser", "monitor1234");
        String userToken = login("monitoruser", "monitor1234");
        insertAdmin("monitoradmin", "monitor1234");
        String adminToken = login("monitoradmin", "monitor1234");

        mvc.perform(get("/admin/monitor/overview"))
           .andExpect(status().isUnauthorized());
        mvc.perform(get("/admin/monitor/overview").header("Authorization", "Bearer " + userToken))
           .andExpect(status().isForbidden());
        mvc.perform(get("/admin/monitor/overview").header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.components.length()").value(4))
           .andExpect(jsonPath("$.data.components[0].key").value("backend"))
           .andExpect(jsonPath("$.data.components[0].status").value("UP"))
           .andExpect(jsonPath("$.data.components[1].key").value("database"))
           .andExpect(jsonPath("$.data.components[1].status").value("UP"))
           .andExpect(jsonPath("$.data.components[3].key").value("judge"))
           .andExpect(jsonPath("$.data.components[3].status").value("DOWN"))
           .andExpect(jsonPath("$.data.databasePool.available").value(true))
           .andExpect(jsonPath("$.data.runtime.liveThreads").isNumber())
           .andExpect(jsonPath("$.data.judge.completedByStatus.AC").isNumber())
           .andExpect(jsonPath("$.data.http.requests").isNumber());
    }

    @Test
    void adminPermanentlyDeletesUserAndAllOwnedData() throws Exception {
        long userId = register("deleteTarget", "delete123");
        String userToken = login("deleteTarget", "delete123");
        long otherUserId = register("deleteNeighbor", "neighbor123");
        long adminId = insertAdmin("deleteadmin", "admin1234");
        long otherAdminId = insertAdmin("deleteadminpeer", "admin5678");
        String adminToken = login("deleteadmin", "admin1234");

        jdbc.update("INSERT INTO problem_solution_post "
                + "(problem_id, user_id, title, content, language) VALUES (1, ?, 'target solution', 'body', 'JAVA')",
            userId);
        long targetSolutionId = jdbc.queryForObject(
            "SELECT id FROM problem_solution_post WHERE user_id = ?", Long.class, userId);
        jdbc.update("INSERT INTO problem_solution_post "
                + "(problem_id, user_id, title, content, language) VALUES (1, ?, 'other solution', 'body', 'JAVA')",
            otherUserId);
        long otherSolutionId = jdbc.queryForObject(
            "SELECT id FROM problem_solution_post WHERE user_id = ?", Long.class, otherUserId);
        jdbc.update("INSERT INTO problem_solution_like (solution_id, user_id) VALUES (?, ?)",
            targetSolutionId, otherUserId);
        jdbc.update("INSERT INTO problem_solution_like (solution_id, user_id) VALUES (?, ?)",
            otherSolutionId, userId);
        jdbc.update("INSERT INTO problem_solution_view (solution_id, viewer_user_id) VALUES (?, ?)",
            targetSolutionId, otherUserId);
        jdbc.update("INSERT INTO problem_solution_view (solution_id, viewer_user_id) VALUES (?, ?)",
            otherSolutionId, userId);

        jdbc.update("INSERT INTO judge_submission "
                + "(user_id, problem_id, language, code, status, admission_ticket) "
                + "VALUES (?, 1, 'JAVA', 'class Main {}', 'AC', 'ticket-delete-target')", userId);
        long submissionId = jdbc.queryForObject(
            "SELECT id FROM judge_submission WHERE user_id = ?", Long.class, userId);
        jdbc.update("INSERT INTO judge_case_result (submission_id, case_no, status) VALUES (?, 1, 'AC')",
            submissionId);
        jdbc.update("INSERT INTO learning_event "
                + "(user_id, problem_id, submission_id, event_type) VALUES (?, 1, ?, 'SUBMITTED')",
            userId, submissionId);
        jdbc.update("INSERT INTO user_activity_event "
                + "(event_id, user_id, activity_date, delta, occurred_at) VALUES (?, ?, ?, 1, ?)",
            "submission:" + submissionId, userId, LocalDate.now(), java.sql.Timestamp.from(Instant.now()));
        jdbc.update("INSERT INTO user_activity_daily "
                + "(user_id, activity_date, activity_count) VALUES (?, ?, 1)", userId, LocalDate.now());

        jdbc.update("INSERT INTO user_problem_favorite (user_id, problem_id) VALUES (?, 1)", userId);
        jdbc.update("INSERT INTO problem_favorite_folder (user_id, name) VALUES (?, 'target folder')", userId);
        long folderId = jdbc.queryForObject(
            "SELECT id FROM problem_favorite_folder WHERE user_id = ?", Long.class, userId);
        jdbc.update("INSERT INTO problem_favorite_item (user_id, folder_id, problem_id) VALUES (?, ?, 1)",
            userId, folderId);

        String jobId = UUID.randomUUID().toString();
        String objectKey = "tests/" + jobId + "/input.xlsx";
        jdbc.update("INSERT INTO problem_async_job "
                + "(job_id, job_type, status, created_by, idempotency_key, object_key) "
                + "VALUES (?, 'IMPORT', 'FAILED', ?, ?, ?)", jobId, userId, jobId, objectKey);
        jdbc.update("INSERT INTO problem_publish_job_item "
                + "(item_id, job_id, problem_id, status) VALUES (?, ?, 1, 'FAILED')",
            UUID.randomUUID().toString(), jobId);
        jdbc.update("INSERT INTO problem_async_outbox "
                + "(event_id, job_id, routing_key, payload, status, next_attempt_at) "
                + "VALUES (?, ?, 'test', '{}', 'PENDING', CURRENT_TIMESTAMP)",
            UUID.randomUUID().toString(), jobId);
        jdbc.update("INSERT INTO problem_async_payload (object_key, content) VALUES (?, ?)",
            objectKey, new byte[]{1, 2, 3});

        mvc.perform(delete("/admin/users/" + userId)
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isOk());

        assertCount("sys_user", "id", userId);
        assertCount("sys_user_role", "user_id", userId);
        assertCount("user_session", "user_id", userId);
        assertCount("judge_submission", "user_id", userId);
        assertCount("judge_case_result", "submission_id", submissionId);
        assertCount("learning_event", "user_id", userId);
        assertCount("user_activity_event", "user_id", userId);
        assertCount("user_activity_daily", "user_id", userId);
        assertCount("problem_solution_post", "user_id", userId);
        assertCount("user_problem_favorite", "user_id", userId);
        assertCount("problem_favorite_folder", "user_id", userId);
        assertCount("problem_favorite_item", "user_id", userId);
        assertCount("problem_async_job", "created_by", userId);
        assertCount("problem_publish_job_item", "job_id", jobId);
        assertCount("problem_async_outbox", "job_id", jobId);
        assertCount("problem_async_payload", "object_key", objectKey);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM problem_solution_like WHERE solution_id IN (?, ?)",
            Integer.class, targetSolutionId, otherSolutionId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM problem_solution_view WHERE solution_id IN (?, ?)",
            Integer.class, targetSolutionId, otherSolutionId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM problem_solution_post WHERE id = ?",
            Integer.class, otherSolutionId)).isEqualTo(1);

        mvc.perform(get("/user/me").header("Authorization", "Bearer " + userToken))
           .andExpect(status().isUnauthorized());
        mvc.perform(delete("/admin/users/" + adminId)
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能删除自己"));
        mvc.perform(delete("/admin/users/" + otherAdminId)
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能删除管理员账号"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id = ?",
            Integer.class, otherAdminId)).isEqualTo(1);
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

    private void insertSubmission(long userId, LocalDateTime createTime) {
        jdbc.update("INSERT INTO judge_submission "
                + "(user_id, problem_id, language, code, status, create_time) VALUES (?, ?, ?, ?, ?, ?)",
            userId, 1L, "JAVA", "class Main {}", "AC", createTime);
    }

    private void assertCount(String table, String column, Object value) {
        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, value);
        assertThat(count).isZero();
    }
}

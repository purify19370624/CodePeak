package com.codeleap;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.codeleap.user.mapper.SysUserMapper;
import com.codeleap.user.entity.SysUser;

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
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"bob\",\"password\":\"bob12345\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("用户名已存在"));
        mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"bob\",\"password\":\"nope\"}"))
           .andExpect(status().isUnauthorized());
        // 密码太短 → 参数校验 400
        mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"carol\",\"password\":\"123\"}"))
           .andExpect(status().isBadRequest());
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

        // 启用并授予 ADMIN：角色每请求读库，旧 token 立刻能进后台
        mvc.perform(put("/admin/users/" + userId + "/status").param("status", "0")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isOk());
        mvc.perform(put("/admin/users/" + userId + "/roles").contentType(APPLICATION_JSON)
                .header("Authorization", "Bearer " + adminToken)
                .content("{\"roleCodes\":[\"USER\",\"ADMIN\"]}"))
           .andExpect(status().isOk());
        mvc.perform(get("/admin/users").header("Authorization", "Bearer " + userToken))
           .andExpect(status().isOk());

        // 管理员不能禁用自己
        mvc.perform(put("/admin/users/" + adminId + "/status").param("status", "1")
                .header("Authorization", "Bearer " + adminToken))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.message").value("不能禁用自己"));
    }

    private long register(String username, String password) throws Exception {
        String body = mvc.perform(post("/user/register").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.data.password").doesNotExist())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("id").asLong();
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/user/login").contentType(APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
           .andExpect(status().isOk())
           .andReturn().getResponse().getContentAsString();
        return om.readTree(body).path("data").path("token").asText();
    }

    private long insertAdmin(String username, String password) {
        SysUser admin = new SysUser();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setNickname(username);
        admin.setStatus(0);
        admin.setGender(0);
        admin.setDeleted(0);
        userMapper.insert(admin);
        jdbc.update("INSERT INTO sys_user_role (user_id, role_id) "
            + "SELECT ?, id FROM sys_role WHERE role_code = 'ADMIN'", admin.getId());
        return admin.getId();
    }
}

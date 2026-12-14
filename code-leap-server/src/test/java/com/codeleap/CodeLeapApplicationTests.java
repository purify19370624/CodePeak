package com.codeleap;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CodeLeapApplicationTests {

    @Autowired
    MockMvc mvc;

    @Test
    void wrapsSuccessAndFailure() throws Exception {
        mvc.perform(get("/health"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.code").value(0))
           .andExpect(jsonPath("$.data").value("ok"));

        mvc.perform(get("/health").param("fail", "true"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value(400))
           .andExpect(jsonPath("$.message").value("boom"));
    }

    @Test
    void rejectsAnonymousRequestOnProtectedPath() throws Exception {
        // 拦截器在全站生效，未登录时连不存在的路径也先返回 401
        mvc.perform(get("/user/profile"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value(401));
    }
}

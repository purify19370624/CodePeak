package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "judge.worker.enabled=false")
@ActiveProfiles("test")
class JudgeWorkerRoleTests {

    @Autowired ApplicationContext context;

    @Test
    void apiRoleDoesNotCreateJudgeWorker() {
        assertTrue(context.getBeansOfType(JudgeTaskService.class).isEmpty());
    }
}

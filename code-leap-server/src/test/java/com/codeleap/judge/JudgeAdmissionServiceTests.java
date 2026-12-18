package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.List;

import com.codeleap.common.BizException;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class JudgeAdmissionServiceTests {

    @Mock StringRedisTemplate redisTemplate;
    @Mock JudgeSubmissionMapper submissionMapper;

    @Test
    void disabledAdmissionFallsBackWithoutTouchingRedis() {
        JudgeAdmissionService service = service(false);

        assertNull(service.acquire(7L));
        verifyNoInteractions(redisTemplate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void allowedSubmissionReceivesTicket() {
        doReturn(List.of(1L, "ticket")).when(redisTemplate)
            .execute(any(RedisScript.class), anyList(), any(Object[].class));
        JudgeAdmissionService service = service(true);

        JudgeAdmissionService.AdmissionTicket ticket = service.acquire(7L);

        assertEquals(7L, ticket.userId());
        assertEquals(36, ticket.id().length());
    }

    @Test
    @SuppressWarnings("unchecked")
    void queueFullRejectionUsesExisting429Contract() {
        doReturn(List.of(0L, "QUEUE_FULL")).when(redisTemplate)
            .execute(any(RedisScript.class), anyList(), any(Object[].class));
        JudgeAdmissionService service = service(true);

        BizException error = assertThrows(BizException.class, () -> service.acquire(7L));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());
        assertEquals("判题队列已满，请稍后再试", error.getMessage());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisFailureFallsBackToDatabaseAdmission() {
        doThrow(new RedisConnectionFailureException("down")).when(redisTemplate)
            .execute(any(RedisScript.class), anyList(), any(Object[].class));
        JudgeAdmissionService service = service(true);

        assertNull(service.acquire(7L));
    }

    private JudgeAdmissionService service(boolean enabled) {
        return new JudgeAdmissionService(redisTemplate, submissionMapper, new SimpleMeterRegistry(),
            enabled, Duration.ofSeconds(30), 10, 3, 200);
    }
}

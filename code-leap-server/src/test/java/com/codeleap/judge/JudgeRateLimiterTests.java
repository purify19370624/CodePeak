package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.codeleap.common.BizException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class JudgeRateLimiterTests {

    @Test
    void localFallbackEnforcesPerUserWindow() {
        JudgeRateLimiter limiter = new JudgeRateLimiter(null, 2, false);

        assertDoesNotThrow(() -> limiter.checkAndConsume(101L));
        assertDoesNotThrow(() -> limiter.checkAndConsume(101L));
        BizException error = assertThrows(BizException.class, () -> limiter.checkAndConsume(101L));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());
        assertDoesNotThrow(() -> limiter.checkAndConsume(102L));
    }
}

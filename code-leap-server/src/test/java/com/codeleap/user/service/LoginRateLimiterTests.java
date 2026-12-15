package com.codeleap.user.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.codeleap.common.BizException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class LoginRateLimiterTests {

    @Test
    void limitsFailedAttemptsPerUserAndResetsAfterSuccess() {
        LoginRateLimiter limiter = new LoginRateLimiter(null, false, 2, 10, 900);

        limiter.assertAllowed("alice", "10.0.0.1");
        limiter.recordFailure("alice", "10.0.0.1");
        limiter.recordFailure("alice", "10.0.0.1");
        BizException error = assertThrows(BizException.class,
            () -> limiter.assertAllowed("alice", "10.0.0.2"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());

        limiter.reset("alice", "10.0.0.2");
        assertDoesNotThrow(() -> limiter.assertAllowed("alice", "10.0.0.2"));
    }

    @Test
    void limitsFailuresAcrossDifferentUsernamesFromOneAddress() {
        LoginRateLimiter limiter = new LoginRateLimiter(null, false, 5, 2, 900);

        limiter.recordFailure("alice", "10.0.0.8");
        limiter.recordFailure("bob", "10.0.0.8");

        BizException error = assertThrows(BizException.class,
            () -> limiter.assertAllowed("carol", "10.0.0.8"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatus());
    }
}

package com.codeleap.user.service;

import java.util.List;

import com.codeleap.activity.ActivityRecordingService;
import com.codeleap.judge.JudgeAdmissionService;
import com.codeleap.judge.JudgeRateLimiter;
import com.codeleap.judge.JudgeResultCacheService;
import com.codeleap.learning.LearningDashboardCacheService;
import com.codeleap.recommendation.RecommendationCacheService;
import com.codeleap.security.AuthCacheService;

import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class UserCacheCleanupServiceTests {

    @Test
    void purgesEveryUserScopedCacheNamespace() {
        AuthCacheService auth = mock(AuthCacheService.class);
        LoginRateLimiter login = mock(LoginRateLimiter.class);
        EmailVerificationService email = mock(EmailVerificationService.class);
        ActivityRecordingService activity = mock(ActivityRecordingService.class);
        LearningDashboardCacheService learning = mock(LearningDashboardCacheService.class);
        JudgeAdmissionService admission = mock(JudgeAdmissionService.class);
        JudgeRateLimiter judgeRate = mock(JudgeRateLimiter.class);
        JudgeResultCacheService judgeResults = mock(JudgeResultCacheService.class);
        RecommendationCacheService recommendations = mock(RecommendationCacheService.class);
        UserCacheCleanupService service = new UserCacheCleanupService(
            auth, login, email, activity, learning, admission, judgeRate, judgeResults, recommendations);
        List<String> sessions = List.of("session-a", "session-b");
        List<String> tickets = List.of("ticket-a");

        service.purgeUser(42L, "alice", "alice@example.com", sessions, tickets);

        verify(auth).purgeAll(sessions);
        verify(login).purgeUser("alice", "alice@example.com");
        verify(email).purgeUser(42L, "alice@example.com");
        verify(activity).purgeUserCache(42L);
        verify(learning).purgeUser(42L);
        verify(admission).purgeUser(42L, tickets);
        verify(judgeRate).purgeUser(42L);
        verify(judgeResults).purgeUser(42L);
        verify(recommendations).purgeUser(42L);
    }
}

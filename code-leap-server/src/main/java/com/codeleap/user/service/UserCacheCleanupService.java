package com.codeleap.user.service;

import java.util.List;

import com.codeleap.activity.ActivityRecordingService;
import com.codeleap.judge.JudgeAdmissionService;
import com.codeleap.judge.JudgeRateLimiter;
import com.codeleap.judge.JudgeResultCacheService;
import com.codeleap.learning.LearningDashboardCacheService;
import com.codeleap.recommendation.RecommendationCacheService;
import com.codeleap.security.AuthCacheService;

import org.springframework.stereotype.Service;

/** Clears every Redis and process-local cache namespace keyed by a deleted user. */
@Service
public class UserCacheCleanupService {

    private final AuthCacheService authCache;
    private final LoginRateLimiter loginRateLimiter;
    private final EmailVerificationService emailVerification;
    private final ActivityRecordingService activityRecording;
    private final LearningDashboardCacheService learningDashboardCache;
    private final JudgeAdmissionService judgeAdmission;
    private final JudgeRateLimiter judgeRateLimiter;
    private final JudgeResultCacheService judgeResultCache;
    private final RecommendationCacheService recommendationCache;

    public UserCacheCleanupService(AuthCacheService authCache,
                                   LoginRateLimiter loginRateLimiter,
                                   EmailVerificationService emailVerification,
                                   ActivityRecordingService activityRecording,
                                   LearningDashboardCacheService learningDashboardCache,
                                   JudgeAdmissionService judgeAdmission,
                                   JudgeRateLimiter judgeRateLimiter,
                                   JudgeResultCacheService judgeResultCache,
                                   RecommendationCacheService recommendationCache) {
        this.authCache = authCache;
        this.loginRateLimiter = loginRateLimiter;
        this.emailVerification = emailVerification;
        this.activityRecording = activityRecording;
        this.learningDashboardCache = learningDashboardCache;
        this.judgeAdmission = judgeAdmission;
        this.judgeRateLimiter = judgeRateLimiter;
        this.judgeResultCache = judgeResultCache;
        this.recommendationCache = recommendationCache;
    }

    public void purgeUser(Long userId, String username, String email,
                          List<String> sessionIds, List<String> judgeTicketIds) {
        authCache.purgeAll(sessionIds);
        loginRateLimiter.purgeUser(username, email);
        emailVerification.purgeUser(userId, email);
        activityRecording.purgeUserCache(userId);
        learningDashboardCache.purgeUser(userId);
        judgeAdmission.purgeUser(userId, judgeTicketIds);
        judgeRateLimiter.purgeUser(userId);
        judgeResultCache.purgeUser(userId);
        recommendationCache.purgeUser(userId);
    }
}

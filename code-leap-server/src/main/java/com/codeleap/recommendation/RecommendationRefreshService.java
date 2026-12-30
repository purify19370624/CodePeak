package com.codeleap.recommendation;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/** 批量领取待更新用户，完成 MySQL 快照与 Redis 写入后才确认队列。 */
@Service
public class RecommendationRefreshService {
    private static final Logger log = LoggerFactory.getLogger(RecommendationRefreshService.class);
    private static final int MAX_CLAIM_RETRIES = 3;

    private final RecommendationStateMapper stateMapper;
    private final RecommendationSnapshotMapper snapshotMapper;
    private final PersonalizedRecommendationService scoringWorkflow;
    private final RecommendationCacheService cacheService;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final int batchSize;
    private final Duration leaseDuration;

    public RecommendationRefreshService(RecommendationStateMapper stateMapper,
                                        RecommendationSnapshotMapper snapshotMapper,
                                        PersonalizedRecommendationService scoringWorkflow,
                                        RecommendationCacheService cacheService,
                                        ObjectMapper objectMapper, Clock clock,
                                        @Value("${recommendation.refresh.batch-size:100}") int batchSize,
                                        @Value("${recommendation.refresh.lease-duration:15m}") Duration leaseDuration) {
        this.stateMapper = stateMapper;
        this.snapshotMapper = snapshotMapper;
        this.scoringWorkflow = scoringWorkflow;
        this.cacheService = cacheService;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.batchSize = Math.max(1, batchSize);
        this.leaseDuration = leaseDuration == null || leaseDuration.isZero() || leaseDuration.isNegative()
            ? Duration.ofMinutes(15) : leaseDuration;
    }

    public RefreshResult refreshPending() {
        int refreshed = 0;
        int failed = 0;
        for (int index = 0; index < batchSize; index++) {
            ClaimedTask task = claimNext();
            if (task == null) break;
            if (refresh(task)) refreshed++;
            else failed++;
        }
        return new RefreshResult(refreshed, failed);
    }

    private ClaimedTask claimNext() {
        for (int attempt = 0; attempt < MAX_CLAIM_RETRIES; attempt++) {
            LocalDateTime now = LocalDateTime.now(clock);
            RecommendationRefreshTaskRow candidate = stateMapper.selectClaimCandidate(now);
            if (candidate == null) return null;
            // 列宽 64，单个 UUID 足够区分同实例内同时领取的不同用户任务。
            String leaseOwner = UUID.randomUUID().toString();
            if (stateMapper.claim(candidate.getUserId(), candidate.getChangeVersion(), leaseOwner,
                now.plus(leaseDuration), now) == 1) {
                return new ClaimedTask(candidate.getUserId(), candidate.getChangeVersion(), leaseOwner);
            }
        }
        return null;
    }

    private boolean refresh(ClaimedTask task) {
        try {
            RecommendationResultVO result = scoringWorkflow.recommend(task.userId());
            LocalDateTime computedAt = LocalDateTime.now(clock);
            String payload = objectMapper.writeValueAsString(result);
            snapshotMapper.upsert(task.userId(), payload, task.changeVersion(), result.generatedAt(), computedAt);

            if (!cacheService.put(task.userId(), result)) {
                failed(task, "REDIS_REFRESH_FAILED");
                return false;
            }
            int acknowledged = stateMapper.acknowledge(task.userId(), task.changeVersion(), task.owner());
            if (acknowledged == 0) {
                // 计算期间又发生了学情变化：保留新版本任务，下一轮继续刷新。
                stateMapper.releaseLease(task.userId(), task.owner());
            }
            return true;
        } catch (Exception error) {
            log.warn("Personalized recommendation refresh failed for user {}: {}", task.userId(),
                error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            failed(task, error.getClass().getSimpleName());
            return false;
        }
    }

    private void failed(ClaimedTask task, String error) {
        try {
            String message = error.length() > 512 ? error.substring(0, 512) : error;
            int updated = stateMapper.recordFailure(task.userId(), task.changeVersion(), task.owner(), message);
            if (updated == 0) stateMapper.releaseLease(task.userId(), task.owner());
        } catch (Exception releaseError) {
            // 释放失败时租约到期后仍可重新领取，不覆盖原始失败原因。
            log.warn("Unable to release recommendation refresh lease for user {}: {}", task.userId(),
                releaseError.getMessage());
        }
    }

    private record ClaimedTask(long userId, long changeVersion, String owner) {
    }

    public record RefreshResult(int refreshed, int failed) {
        public int processed() {
            return refreshed + failed;
        }
    }
}

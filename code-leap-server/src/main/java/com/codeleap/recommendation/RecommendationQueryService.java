package com.codeleap.recommendation;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

/** 页面读取只走 Redis → MySQL 快照；没有快照时仅登记首次生成任务，不同步执行算法。 */
@Service
public class RecommendationQueryService {
    private static final Logger log = LoggerFactory.getLogger(RecommendationQueryService.class);

    private final RecommendationCacheService cacheService;
    private final RecommendationSnapshotMapper snapshotMapper;
    private final RecommendationChangeMarker changeMarker;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RecommendationQueryService(RecommendationCacheService cacheService,
                                      RecommendationSnapshotMapper snapshotMapper,
                                      RecommendationChangeMarker changeMarker,
                                      ObjectMapper objectMapper, Clock clock) {
        this.cacheService = cacheService;
        this.snapshotMapper = snapshotMapper;
        this.changeMarker = changeMarker;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public RecommendationViewVO get(long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        RecommendationResultVO cached = cacheService.get(userId);
        if (cached != null && cached.isCurrentAlgorithm()) return RecommendationViewVO.ready(cached, now);
        if (cached != null) cacheService.purgeUser(userId);

        RecommendationSnapshotRow snapshot = snapshotMapper.findByUserId(userId);
        if (snapshot != null) {
            try {
                RecommendationResultVO stored = objectMapper.readValue(snapshot.getPayloadJson(),
                    RecommendationResultVO.class);
                if (stored.isCurrentAlgorithm()) {
                    cacheService.put(userId, stored);
                    return RecommendationViewVO.ready(stored, now);
                }
            } catch (Exception error) {
                log.error("Stored recommendation snapshot is unreadable for user {}; scheduling repair",
                    userId, error);
            }
        }

        // 首次访问或快照损坏时，只登记/修复任务；真正的评分仍由定时任务完成。
        changeMarker.ensurePending(userId);
        return RecommendationViewVO.pending(now);
    }
}

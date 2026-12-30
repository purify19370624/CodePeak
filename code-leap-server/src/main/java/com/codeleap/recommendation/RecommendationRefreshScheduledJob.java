package com.codeleap.recommendation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RecommendationRefreshScheduledJob {
    private static final Logger log = LoggerFactory.getLogger(RecommendationRefreshScheduledJob.class);

    private final RecommendationRefreshService refreshService;
    private final boolean enabled;

    public RecommendationRefreshScheduledJob(RecommendationRefreshService refreshService,
                                             @Value("${recommendation.refresh.enabled:true}") boolean enabled) {
        this.refreshService = refreshService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${recommendation.refresh.cron:0 */10 * * * *}",
        zone = "${recommendation.refresh.zone:Asia/Shanghai}")
    public void run() {
        if (!enabled) return;
        try {
            RecommendationRefreshService.RefreshResult result = refreshService.refreshPending();
            if (result.processed() > 0) {
                log.info("Personalized recommendation refresh batch: refreshed={}, failed={}",
                    result.refreshed(), result.failed());
            }
        } catch (Exception error) {
            log.error("Personalized recommendation refresh batch failed", error);
        }
    }
}

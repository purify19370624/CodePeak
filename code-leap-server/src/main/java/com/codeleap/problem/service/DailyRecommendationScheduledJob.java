package com.codeleap.problem.service;

import java.time.Clock;
import java.time.LocalDate;

import com.codeleap.problem.dto.DailyRecommendationPlan;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DailyRecommendationScheduledJob {

    private static final Logger log = LoggerFactory.getLogger(DailyRecommendationScheduledJob.class);

    private final DailyRecommendationTaskService taskService;
    private final DailyRecommendationCacheService cacheService;
    private final DailyRecommendationLock lock;
    private final Clock clock;
    private final boolean enabled;

    public DailyRecommendationScheduledJob(
            DailyRecommendationTaskService taskService,
            DailyRecommendationCacheService cacheService,
            DailyRecommendationLock lock,
            Clock clock,
            @Value("${problem.daily-recommend.enabled:true}") boolean enabled) {
        this.taskService = taskService;
        this.cacheService = cacheService;
        this.lock = lock;
        this.clock = clock;
        this.enabled = enabled;
    }

    @Scheduled(
        cron = "${problem.daily-recommend.cron:0 5 0 * * *}",
        zone = "${problem.daily-recommend.zone:Asia/Shanghai}")
    public void run() {
        runFor(LocalDate.now(clock));
    }

    /** 服务重启后立即补偿当天配置，避免停机期间错过凌晨任务。 */
    @EventListener(ApplicationReadyEvent.class)
    public void runOnStartup() {
        runFor(LocalDate.now(clock));
    }

    /** Public for an operations replay endpoint or a targeted test; normal execution is scheduled. */
    public boolean runFor(LocalDate date) {
        if (!enabled) {
            return false;
        }
        String token = lock.tryAcquire(date);
        if (token == null) {
            return false;
        }
        try {
            DailyRecommendationPlan plan = taskService.rebuild(date);
            try {
                cacheService.write(date, plan.config(), plan.candidates());
            } catch (RuntimeException error) {
                // MySQL is already committed. The online endpoint will fall back to it until the next replay.
                log.warn("Daily recommendation config was persisted but Redis refresh failed for {}: {}",
                    date, error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            }
            log.info("Daily recommendation rebuilt for {}: limitN={}, mode={}, candidates={}",
                date, plan.config().limitN(), plan.config().algorithmMode(), plan.candidates().size());
            return true;
        } catch (RuntimeException error) {
            log.error("Daily recommendation task failed for {}", date, error);
            return false;
        } finally {
            lock.release(date, token);
        }
    }
}

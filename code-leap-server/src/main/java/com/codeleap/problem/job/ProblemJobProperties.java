package com.codeleap.problem.job;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

@Data
@Component
@ConfigurationProperties(prefix = "problem.jobs")
public class ProblemJobProperties {
    private boolean enabled = true;
    private boolean outboxEnabled = true;
    private String exchange = "codeleap.problem.jobs";
    private String importQueue = "codeleap.problem.import.v1";
    private String publishQueue = "codeleap.problem.publish.v1";
    private String deadQueue = "codeleap.problem.jobs.dead";
    /** 导入队列使用多少个独立 Channel；每份 Excel 仍是一个原子任务。 */
    private int importConsumers = 2;
    /** 发布队列使用多少个独立 Channel，每个 Channel 同时只处理一道题。 */
    private int publishConsumers = 3;
    private Duration leaseDuration = Duration.ofMinutes(30);
    private int maxAttempts = 5;
    private Duration retryDelay = Duration.ofSeconds(30);
    private long outboxPollIntervalMs = 1000;

    public static final String IMPORT_ROUTING = "problem.import.v1";
    public static final String PUBLISH_ROUTING = "problem.publish.v1";
}

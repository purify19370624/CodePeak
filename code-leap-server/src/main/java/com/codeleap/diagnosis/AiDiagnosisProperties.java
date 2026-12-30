package com.codeleap.diagnosis;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

@Data
@Component
@ConfigurationProperties(prefix = "ai.diagnosis")
public class AiDiagnosisProperties {
    private boolean workerEnabled = true;
    private int maxAttempts = 3;
    private int leaseSeconds = 180;
    private int retryBaseSeconds = 30;
    private int retryMaxSeconds = 900;
    private int pollBatchSize = 50;
    private String promptVersion = "diagnosis-v3-function-only";
    private String schemaVersion = "result-v2";
    private boolean rabbitEnabled = true;
    private String exchange = "code-leap.ai-diagnosis";
    private String queue = "code-leap.ai-diagnosis.work";
    private String routingKey = "diagnosis.run";
    private Executor executor = new Executor();
    private Model model = new Model();

    @Data
    public static class Executor {
        private int coreSize = 2;
        private int maxSize = 8;
        private int queueCapacity = 100;
    }

    @Data
    public static class Model {
        private String baseUrl = "https://api.moonshot.cn/v1";
        private String apiKey = "";
        private String name = "kimi-k3";
        private int readTimeoutMs = 60000;
        private String reasoningEffort = "low";
        private int maxOutputTokens = 1800;
    }
}

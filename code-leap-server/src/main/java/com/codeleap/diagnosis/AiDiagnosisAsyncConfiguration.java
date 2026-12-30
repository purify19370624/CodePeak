package com.codeleap.diagnosis;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AiDiagnosisAsyncConfiguration {

    @Bean(name = "aiDiagnosisExecutor")
    public ThreadPoolTaskExecutor aiDiagnosisExecutor(AiDiagnosisProperties properties) {
        AiDiagnosisProperties.Executor settings = properties.getExecutor();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1, settings.getCoreSize()));
        executor.setMaxPoolSize(Math.max(executor.getCorePoolSize(), settings.getMaxSize()));
        executor.setQueueCapacity(Math.max(0, settings.getQueueCapacity()));
        executor.setThreadNamePrefix("ai-diagnosis-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(false);
        executor.initialize();
        return executor;
    }
}

package com.codeleap.problem.version;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.codeleap.judge.JudgeCapacityLimiter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PublicationValidationConfiguration {

    @Bean(destroyMethod = "shutdownNow")
    ExecutorService publicationValidationExecutor(JudgeCapacityLimiter capacityLimiter) {
        int threads = capacityLimiter.capacity();
        AtomicInteger threadNo = new AtomicInteger();
        return Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable,
                "publication-validation-" + threadNo.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }
}

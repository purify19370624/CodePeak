package com.codeleap.judge;

import java.util.concurrent.Semaphore;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 用户判题与发布验题共享的 go-judge 并发容量。
 * 一次完整判题或一门语言的验题持有一个名额，避免两个入口各自占满 JUDGE_PARALLELISM。
 */
@Component
public class JudgeCapacityLimiter {

    private final Semaphore slots;
    private final int capacity;

    public JudgeCapacityLimiter(@Value("${judge.parallelism:2}") int capacity,
                                MeterRegistry meterRegistry) {
        this.capacity = Math.max(1, capacity);
        this.slots = new Semaphore(this.capacity, true);
        Gauge.builder("judge.capacity.available", slots, Semaphore::availablePermits)
            .description("用户判题和发布验题共享的剩余判题容量")
            .register(meterRegistry);
        Gauge.builder("judge.capacity.total", this, JudgeCapacityLimiter::capacity)
            .description("用户判题和发布验题共享的总判题容量")
            .register(meterRegistry);
    }

    public boolean tryAcquire() {
        return slots.tryAcquire();
    }

    public void acquire() throws InterruptedException {
        slots.acquire();
    }

    public void release() {
        slots.release();
    }

    public int capacity() {
        return capacity;
    }
}

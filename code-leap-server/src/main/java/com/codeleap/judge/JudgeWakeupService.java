package com.codeleap.judge;

import org.springframework.stereotype.Service;

/** API 与 worker 拆分后的提交唤醒入口。第一版仍由 worker 查库，后续可替换为 Redis Streams 通知。 */
@Service
public class JudgeWakeupService {

    public void wakeUp(Long submissionId) {
        // 数据库是任务队列事实来源；worker 按 dispatch-interval 持续查库。
    }
}

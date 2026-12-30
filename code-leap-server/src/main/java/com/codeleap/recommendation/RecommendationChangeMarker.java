package com.codeleap.recommendation;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.stereotype.Component;

/** 可加入判题或 AI 归因的既有事务；主事务回滚时，待更新标记也会一起回滚。 */
@Component
public class RecommendationChangeMarker {
    private final RecommendationStateMapper mapper;
    private final Clock clock;

    public RecommendationChangeMarker(RecommendationStateMapper mapper, Clock clock) {
        this.mapper = mapper;
        this.clock = clock;
    }

    public void markChanged(long userId) {
        mapper.markChanged(userId, LocalDateTime.now(clock));
    }

    public void ensurePending(long userId) {
        mapper.ensurePending(userId, LocalDateTime.now(clock));
    }
}

package com.codeleap.analytics;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record LearningAiAdviceVO(
    Long id,
    String summary,
    List<Priority> priorities,
    List<KnowledgeFocus> focusPoints,
    List<String> actionPlan,
    String modelName,
    LocalDateTime generatedAt
) {
    public record Priority(String title, String evidence, String action) {
    }

    public record KnowledgeFocus(String knowledgePoint, String analysis, String suggestion) {
    }
}

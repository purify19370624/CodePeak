package com.codeleap.analytics;

import lombok.Data;

@Data
public class KnowledgeMasteryRow {
    private Long tagId;
    private String tagName;
    private String description;
    private Long practicedProblems;
    private Long passedProblems;
    private Long firstSubmissionPassed;
}

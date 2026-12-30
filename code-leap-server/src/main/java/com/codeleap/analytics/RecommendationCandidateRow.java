package com.codeleap.analytics;

import lombok.Data;

@Data
public class RecommendationCandidateRow {
    private Long problemId;
    private Integer problemNo;
    private String title;
    private Integer difficulty;
    private Long tagId;
    private String tagName;
}

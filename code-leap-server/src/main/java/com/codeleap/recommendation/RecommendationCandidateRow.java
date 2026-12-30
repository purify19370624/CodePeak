package com.codeleap.recommendation;

import lombok.Data;

/** 一道候选题目与一个知识点标签的关联行。 */
@Data
public class RecommendationCandidateRow {
    private Long problemId;
    private Integer problemNo;
    private String title;
    private Integer difficulty;
    private Long tagId;
    private String tagName;
}

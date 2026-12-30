package com.codeleap.recommendation;

import lombok.Data;

/** 单个知识点下，用户做过和已经通过的题目数。 */
@Data
public class KnowledgeMasteryRow {
    private Long tagId;
    private String tagName;
    private Long practicedProblems;
    private Long passedProblems;
}

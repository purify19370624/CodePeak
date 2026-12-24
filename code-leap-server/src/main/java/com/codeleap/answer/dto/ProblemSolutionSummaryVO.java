package com.codeleap.answer.dto;

import java.time.LocalDateTime;

/** 左侧题解列表中的摘要项。 */
public record ProblemSolutionSummaryVO(
    Long id,
    Long problemId,
    String title,
    String excerpt,
    String language,
    boolean hasCode,
    Long authorId,
    String authorName,
    String authorAvatar,
    LocalDateTime createTime,
    boolean mine,
    long viewCount,
    long likeCount,
    boolean liked
) {
}

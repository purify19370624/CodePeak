package com.codeleap.answer.dto;

import java.time.LocalDateTime;

/** 在当前题目面板内阅读的题解详情。 */
public record ProblemSolutionDetailVO(
    Long id,
    Long problemId,
    String title,
    String content,
    String language,
    String code,
    Long authorId,
    String authorName,
    String authorAvatar,
    LocalDateTime createTime,
    LocalDateTime updateTime,
    boolean mine,
    long viewCount,
    long likeCount,
    boolean liked
) {
}

package com.codeleap.recommendation;

import java.time.LocalDateTime;

import lombok.Data;

/** 一条 AI 归因所指向的知识点；同一个 resultId 只会计数一次。 */
@Data
public class RecentAiErrorRow {
    private Long resultId;
    private String primaryCategory;
    private LocalDateTime createTime;
    private String tagName;
}

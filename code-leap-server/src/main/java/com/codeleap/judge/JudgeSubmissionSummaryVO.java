package com.codeleap.judge;

import java.time.LocalDateTime;

/** 提交历史列表项，不包含可能达到 64KB 的源代码。 */
public record JudgeSubmissionSummaryVO(
    Long id,
    Long problemId,
    String problemTitle,
    String language,
    String status,
    Integer timeUsedMs,
    Integer memoryUsedKb,
    LocalDateTime createTime,
    LocalDateTime finishedAt
) {

    public static JudgeSubmissionSummaryVO of(JudgeSubmission submission, String problemTitle) {
        return new JudgeSubmissionSummaryVO(submission.getId(), submission.getProblemId(), problemTitle,
            submission.getLanguage(), submission.getStatus(), submission.getTimeUsedMs(),
            submission.getMemoryUsedKb(), submission.getCreateTime(), submission.getFinishedAt());
    }
}

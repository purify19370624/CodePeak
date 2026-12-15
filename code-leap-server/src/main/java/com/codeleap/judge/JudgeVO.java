package com.codeleap.judge;

import java.time.LocalDateTime;
import java.util.List;

public record JudgeVO(
    Long id,
    Long problemId,
    String language,
    String status,
    Integer timeUsedMs,
    Integer memoryUsedKb,
    String errorMessage,
    LocalDateTime createTime,
    LocalDateTime startedAt,
    LocalDateTime finishedAt,
    String code,
    List<JudgeCaseResultVO> cases
) {

    public static JudgeVO of(JudgeSubmission submission, List<JudgeCaseResultVO> cases) {
        return new JudgeVO(submission.getId(), submission.getProblemId(), submission.getLanguage(),
            submission.getStatus(), submission.getTimeUsedMs(), submission.getMemoryUsedKb(),
            submission.getErrorMessage(), submission.getCreateTime(), submission.getStartedAt(),
            submission.getFinishedAt(), submission.getCode(), cases);
    }
}

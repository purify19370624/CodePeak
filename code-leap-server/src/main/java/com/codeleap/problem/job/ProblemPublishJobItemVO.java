package com.codeleap.problem.job;

import java.time.LocalDateTime;

public record ProblemPublishJobItemVO(
    String itemId,
    long problemId,
    Long candidateVersionId,
    String status,
    String errorCode,
    String errorMessage,
    LocalDateTime updateTime,
    LocalDateTime finishedTime
) {
    public static ProblemPublishJobItemVO from(ProblemAsyncJobRepository.ItemRecord item) {
        return new ProblemPublishJobItemVO(item.itemId(), item.problemId(), item.candidateVersionId(),
            item.status(), item.errorCode(), item.errorMessage(), item.updateTime(), item.finishedTime());
    }
}

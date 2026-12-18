package com.codeleap.answer.dto;

/** 当前用户对某题诊断、提示和完整参考答案的分阶段访问状态。 */
public record AnswerAccessVO(
    boolean unlocked,
    long submissionCount,
    long completedAttempts,
    long failedAttempts,
    int availableHintCount,
    String nextStep
) {
}

package com.codeleap.answer.dto;

/** 当前用户对某题参考答案的访问状态。 */
public record AnswerAccessVO(boolean unlocked, long submissionCount) {
}

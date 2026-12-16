package com.codeleap.answer.dto;

import java.time.LocalDateTime;
import java.util.Map;

import com.codeleap.answer.entity.ProblemAnswer;

/** 解锁后返回的参考答案。 */
public record ReferenceAnswerVO(Long problemId, String content, Map<String, String> solutions,
                                LocalDateTime updateTime) {

    public static ReferenceAnswerVO of(Long problemId, ProblemAnswer answer, Map<String, String> solutions) {
        return new ReferenceAnswerVO(problemId, answer.getReferenceAnswer(), solutions, answer.getUpdateTime());
    }
}

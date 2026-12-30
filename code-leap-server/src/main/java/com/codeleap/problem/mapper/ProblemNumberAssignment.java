package com.codeleap.problem.mapper;

/** 批量更新题号时的 (题目 ID, 新题号) 映射。 */
public record ProblemNumberAssignment(Long id, Integer problemNo) {
}

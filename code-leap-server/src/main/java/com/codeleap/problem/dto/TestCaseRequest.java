package com.codeleap.problem.dto;

/** 测试用例，输入输出都允许为空（有的题没有输入）。 */
public record TestCaseRequest(String input, String output) {
}

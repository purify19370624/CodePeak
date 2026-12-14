package com.codeleap.problem.dto;

import com.codeleap.problem.entity.ProblemTestCase;

public record TestCaseVO(Long id, String input, String output) {

    public static TestCaseVO of(ProblemTestCase testCase) {
        return new TestCaseVO(testCase.getId(), testCase.getInput(), testCase.getOutput());
    }
}

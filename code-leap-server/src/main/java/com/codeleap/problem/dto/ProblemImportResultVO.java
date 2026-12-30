package com.codeleap.problem.dto;

import java.util.List;

/** 管理员批量导入题目的结果。 */
public record ProblemImportResultVO(int importedCount, List<ImportedProblem> problems) {

    public record ImportedProblem(Long id, String title) {
    }
}

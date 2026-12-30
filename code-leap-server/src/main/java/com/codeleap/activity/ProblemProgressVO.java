package com.codeleap.activity;

import java.util.List;

/** 个人主页练习题与提交通过情况。 */
public record ProblemProgressVO(
    long solvedProblems,
    long totalProblems,
    long solvedEasy,
    long totalEasy,
    long solvedMedium,
    long totalMedium,
    long solvedHard,
    long totalHard,
    long totalSubmissions,
    long acceptedSubmissions,
    double passRate,
    List<LanguageProgressVO> languages,
    List<SkillProgressVO> skills,
    SkillRadarVO skillRadar
) {
}

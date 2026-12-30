package com.codeleap.activity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

@Service
public class ProblemProgressService {

    private static final List<String> SUPPORTED_LANGUAGES = List.of("cpp", "java", "python", "rust", "javascript");

    private final ProblemProgressMapper mapper;

    public ProblemProgressService(ProblemProgressMapper mapper) {
        this.mapper = mapper;
    }

    public ProblemProgressVO get(long userId) {
        long totalProblems = mapper.countTotalProblems();
        long solvedProblems = Math.min(totalProblems, mapper.countSolvedProblems(userId));
        long totalEasy = mapper.countTotalProblemsByDifficulty(1);
        long totalMedium = mapper.countTotalProblemsByDifficulty(2);
        long totalHard = mapper.countTotalProblemsByDifficulty(3);
        long solvedEasy = Math.min(totalEasy, mapper.countSolvedProblemsByDifficulty(userId, 1));
        long solvedMedium = Math.min(totalMedium, mapper.countSolvedProblemsByDifficulty(userId, 2));
        long solvedHard = Math.min(totalHard, mapper.countSolvedProblemsByDifficulty(userId, 3));
        long totalSubmissions = mapper.countSubmissions(userId);
        long acceptedSubmissions = mapper.countAcceptedSubmissions(userId);
        double passRate = totalSubmissions == 0 ? 0.0
            : Math.round(acceptedSubmissions * 10000.0 / totalSubmissions) / 100.0;
        List<LanguageProgressVO> languages = languageProgress(userId);
        List<SkillProgressVO> skills = mapper.selectSkillProgress(userId).stream()
            .map(row -> new SkillProgressVO(row.getName(), row.getSolvedCount() == null ? 0L : row.getSolvedCount()))
            .toList();
        return new ProblemProgressVO(solvedProblems, totalProblems,
            solvedEasy, totalEasy, solvedMedium, totalMedium, solvedHard, totalHard,
            totalSubmissions, acceptedSubmissions, passRate, languages, skills, skillRadar(userId));
    }

    private List<LanguageProgressVO> languageProgress(long userId) {
        Map<String, Long> counts = new HashMap<>();
        for (LanguageProgressRow row : mapper.selectLanguageProgress(userId)) {
            counts.put(row.getLanguage(), row.getSolvedCount() == null ? 0L : row.getSolvedCount());
        }
        List<String> ordered = new ArrayList<>(SUPPORTED_LANGUAGES);
        ordered.sort(Comparator
            .comparingLong((String language) -> counts.getOrDefault(language, 0L))
            .reversed()
            .thenComparingInt(SUPPORTED_LANGUAGES::indexOf));
        return ordered.stream()
            .map(language -> new LanguageProgressVO(language, counts.getOrDefault(language, 0L)))
            .toList();
    }

    private SkillRadarVO skillRadar(long userId) {
        return new SkillRadarVO(
            mapper.countSolvedBySkillCategory(userId, "DATA_STRUCTURE"),
            mapper.countSolvedBySkillCategory(userId, "ALGORITHM"),
            mapper.countSolvedBySkillCategory(userId, "DESIGN"),
            mapper.countSolvedBySkillCategory(userId, "ENGINEERING"));
    }
}

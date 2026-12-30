package com.codeleap.analytics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class LearningRecommendationService {
    private final AnalyticsMapper mapper;
    private final LearningAnalyticsService analyticsService;

    public LearningRecommendationService(AnalyticsMapper mapper, LearningAnalyticsService analyticsService) {
        this.mapper = mapper;
        this.analyticsService = analyticsService;
    }

    public List<RecommendedProblemVO> recommendations(long userId) {
        LearningAnalyticsVO analytics = analyticsService.overview(userId, 14);
        List<LearningAnalyticsVO.KnowledgePoint> targets = analytics.knowledgePoints().stream()
            .filter(point -> MasteryLevel.WEAK.name().equals(point.masteryLevel()))
            .toList();
        boolean fallback = targets.isEmpty();
        if (fallback) {
            targets = analytics.knowledgePoints().stream()
                .filter(point -> MasteryLevel.NEEDS_IMPROVEMENT.name().equals(point.masteryLevel()))
                .toList();
        }
        if (targets.isEmpty()) return List.of();

        Map<Long, TargetTag> targetById = new LinkedHashMap<>();
        targets.stream().limit(6).forEach(point -> targetById.put(point.tagId(),
            new TargetTag(point.tagName(), fallback ? 2.0 : 3.0,
                (100.0 - point.masteryScore()) / 20.0)));
        List<RecommendationCandidateRow> rows = mapper.selectRecommendationCandidates(
            userId, new ArrayList<>(targetById.keySet()));
        Map<Long, CandidateAccumulator> candidates = new LinkedHashMap<>();
        for (RecommendationCandidateRow row : rows) {
            TargetTag target = targetById.get(row.getTagId());
            if (target == null) continue;
            CandidateAccumulator candidate = candidates.computeIfAbsent(row.getProblemId(),
                ignored -> new CandidateAccumulator(row));
            candidate.add(target);
        }
        int passedProblems = analytics.summary().passedProblems();
        double passRate = analytics.summary().problemPassRate();
        return candidates.values().stream()
            .map(candidate -> candidate.toVO(passedProblems, passRate))
            .sorted(Comparator.comparingDouble(RecommendedProblemVO::recommendationScore).reversed()
                .thenComparingInt(RecommendedProblemVO::difficulty)
                .thenComparing(RecommendedProblemVO::problemId))
            .limit(5)
            .toList();
    }

    private static double difficultyFactor(int difficulty, int passedProblems, double passRate) {
        boolean beginner = passedProblems < 3;
        boolean advanced = passedProblems >= 10 && passRate >= 60.0;
        if (beginner) return difficulty == 1 ? 1.15 : difficulty == 2 ? 0.95 : 0.55;
        if (advanced) return difficulty == 1 ? 0.75 : difficulty == 2 ? 1.0 : 1.15;
        return difficulty == 1 ? 0.9 : difficulty == 2 ? 1.1 : 0.8;
    }

    private static String difficultyLabel(int difficulty) {
        return difficulty == 1 ? "简单" : difficulty == 2 ? "中等" : "困难";
    }

    private record TargetTag(String name, double weight, double weaknessBoost) {
    }

    private static final class CandidateAccumulator {
        private final RecommendationCandidateRow problem;
        private final Set<String> matchedTags = new LinkedHashSet<>();
        private double score;

        private CandidateAccumulator(RecommendationCandidateRow problem) {
            this.problem = problem;
        }

        private void add(TargetTag tag) {
            if (!matchedTags.add(tag.name())) return;
            score += tag.weight() + tag.weaknessBoost();
        }

        private RecommendedProblemVO toVO(int passedProblems, double passRate) {
            int difficulty = problem.getDifficulty() == null ? 1 : problem.getDifficulty();
            double total = Math.round(score * difficultyFactor(difficulty, passedProblems, passRate) * 10.0) / 10.0;
            return new RecommendedProblemVO(problem.getProblemId(), problem.getProblemNo(), problem.getTitle(), difficulty,
                difficultyLabel(difficulty), List.copyOf(matchedTags), total);
        }
    }
}

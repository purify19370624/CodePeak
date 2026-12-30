package com.codeleap.analytics;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

/** 学情统计均由本地判题事实计算，AI 不参与分数和等级计算。 */
@Service
public class LearningAnalyticsService {
    static final int MIN_SAMPLE_SIZE = 3;
    private static final List<String> ERROR_STATUS_ORDER = List.of("WA", "CE", "RE", "TLE", "MLE", "OLE", "SE");

    private final AnalyticsMapper mapper;

    public LearningAnalyticsService(AnalyticsMapper mapper) {
        this.mapper = mapper;
    }

    public LearningAnalyticsVO overview(long userId, int requestedTrendDays) {
        int trendDays = Math.min(30, Math.max(7, requestedTrendDays));
        List<SubmissionFactRow> facts = mapper.selectTerminalSubmissions(userId);
        SummaryData summary = summarize(facts);
        List<LearningAnalyticsVO.KnowledgePoint> knowledgePoints = mapper.selectKnowledgeMastery(userId).stream()
            .map(this::knowledgePoint)
            .sorted(Comparator.comparingInt((LearningAnalyticsVO.KnowledgePoint point) -> levelOrder(point.masteryLevel()))
                .thenComparingDouble(LearningAnalyticsVO.KnowledgePoint::masteryScore)
                .thenComparing(Comparator.comparingInt(LearningAnalyticsVO.KnowledgePoint::practicedProblems).reversed())
                .thenComparing(LearningAnalyticsVO.KnowledgePoint::tagName))
            .toList();
        return new LearningAnalyticsVO(summary.toVO(), knowledgePoints, errorDistribution(facts),
            practiceTrend(facts, trendDays));
    }

    private SummaryData summarize(List<SubmissionFactRow> facts) {
        Map<Long, SubmissionFactRow> firstByProblem = new LinkedHashMap<>();
        Set<Long> passedProblems = new HashSet<>();
        int acceptedSubmissions = 0;
        for (SubmissionFactRow fact : facts) {
            firstByProblem.putIfAbsent(fact.getProblemId(), fact);
            if ("AC".equals(fact.getStatus())) {
                passedProblems.add(fact.getProblemId());
                acceptedSubmissions++;
            }
        }
        int practiced = firstByProblem.size();
        int passed = passedProblems.size();
        long firstPassed = firstByProblem.values().stream().filter(item -> "AC".equals(item.getStatus())).count();
        LocalDate today = LocalDate.now();
        LocalDate recentStart = today.minusDays(6);
        int recentSubmissions = 0;
        Set<LocalDate> recentActiveDays = new HashSet<>();
        for (SubmissionFactRow fact : facts) {
            if (fact.getCreateTime() != null) {
                LocalDate date = fact.getCreateTime().toLocalDate();
                if (!date.isBefore(recentStart) && !date.isAfter(today)) {
                    recentSubmissions++;
                    recentActiveDays.add(date);
                }
            }
        }
        return new SummaryData(practiced, passed, facts.size(), acceptedSubmissions,
            percent(passed, practiced), percent(acceptedSubmissions, facts.size()), percent(firstPassed, practiced),
            recentSubmissions, recentActiveDays.size());
    }

    private LearningAnalyticsVO.KnowledgePoint knowledgePoint(KnowledgeMasteryRow row) {
        int practiced = value(row.getPracticedProblems());
        int passed = Math.min(practiced, value(row.getPassedProblems()));
        int firstPassed = Math.min(practiced, value(row.getFirstSubmissionPassed()));
        double passRate = percent(passed, practiced);
        double firstPassRate = percent(firstPassed, practiced);
        double masteryScore = round1(passRate * 0.7 + firstPassRate * 0.3);
        MasteryLevel level = masteryLevel(practiced, masteryScore);
        return new LearningAnalyticsVO.KnowledgePoint(row.getTagId(), row.getTagName(), row.getDescription(),
            practiced, passed, firstPassed, passRate, firstPassRate, masteryScore,
            level.name(), level.label(), level == MasteryLevel.INSUFFICIENT);
    }

    static MasteryLevel masteryLevel(int practicedProblems, double masteryScore) {
        if (practicedProblems < MIN_SAMPLE_SIZE) return MasteryLevel.INSUFFICIENT;
        if (masteryScore < 40.0) return MasteryLevel.WEAK;
        if (masteryScore < 60.0) return MasteryLevel.NEEDS_IMPROVEMENT;
        if (masteryScore < 80.0) return MasteryLevel.BASIC;
        return MasteryLevel.PROFICIENT;
    }

    private static List<LearningAnalyticsVO.ErrorType> errorDistribution(List<SubmissionFactRow> facts) {
        Map<String, Integer> counts = new HashMap<>();
        for (SubmissionFactRow fact : facts) {
            if (!"AC".equals(fact.getStatus()) && ERROR_STATUS_ORDER.contains(fact.getStatus())) {
                counts.merge(fact.getStatus(), 1, Integer::sum);
            }
        }
        List<LearningAnalyticsVO.ErrorType> result = new ArrayList<>();
        for (String status : ERROR_STATUS_ORDER) {
            int count = counts.getOrDefault(status, 0);
            if (count > 0) result.add(new LearningAnalyticsVO.ErrorType(status, count));
        }
        return result;
    }

    private static List<LearningAnalyticsVO.TrendPoint> practiceTrend(List<SubmissionFactRow> facts, int days) {
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(days - 1L);
        Map<LocalDate, int[]> counts = new HashMap<>();
        for (SubmissionFactRow fact : facts) {
            if (fact.getCreateTime() == null) continue;
            LocalDate date = fact.getCreateTime().toLocalDate();
            if (date.isBefore(start) || date.isAfter(today)) continue;
            int[] values = counts.computeIfAbsent(date, ignored -> new int[2]);
            values[0]++;
            if ("AC".equals(fact.getStatus())) values[1]++;
        }
        List<LearningAnalyticsVO.TrendPoint> trend = new ArrayList<>(days);
        for (int index = 0; index < days; index++) {
            LocalDate date = start.plusDays(index);
            int[] values = counts.getOrDefault(date, new int[2]);
            trend.add(new LearningAnalyticsVO.TrendPoint(date, values[0], values[1]));
        }
        return trend;
    }

    private static int levelOrder(String level) {
        try {
            return MasteryLevel.valueOf(level).ordinal();
        } catch (Exception ignored) {
            return MasteryLevel.values().length;
        }
    }

    private static int value(Long value) {
        return value == null ? 0 : Math.max(0, Math.toIntExact(value));
    }

    private static double percent(long numerator, long denominator) {
        return denominator == 0 ? 0.0 : round1(numerator * 100.0 / denominator);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private record SummaryData(int practiced, int passed, int totalSubmissions, int acceptedSubmissions,
                               double problemPassRate, double submissionPassRate, double firstPassRate,
                               int recentSubmissions, int recentActiveDays) {
        LearningAnalyticsVO.Summary toVO() {
            return new LearningAnalyticsVO.Summary(practiced, passed, totalSubmissions, acceptedSubmissions,
                problemPassRate, submissionPassRate, firstPassRate, recentSubmissions, recentActiveDays);
        }
    }
}

package com.codeleap.recommendation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * 纯内存评分器。SQL 负责圈定合法候选，这里负责难度画像、加权和排序。
 * 题库尚无“题目适合训练的错误类型”标签，所以第一版启用知识点与难度两维；
 * 配置权重仍保留 50/30/20，启用维度的原始权重会归一并体现在响应中。
 */
@Service
public class RecommendationScoringService {
    public static final double KNOWLEDGE_WEIGHT = 0.50;
    public static final double DIFFICULTY_WEIGHT = 0.30;
    public static final double ERROR_TYPE_WEIGHT = 0.20;

    static final int RESULT_LIMIT = 5;
    private static final int RECENT_WINDOW_DAYS = 30;
    private static final double RECENCY_HALF_LIFE_DAYS = 14.0;
    private static final double MIN_EVIDENCE_WEIGHT = 0.75;
    private static final double HIGH_PASS_RATE = 0.75;
    private static final double LOW_PASS_RATE = 0.45;
    private static final double MAX_KNOWLEDGE_MATCH = 0.95;
    private static final double SECONDARY_COVERAGE_BONUS = 0.05;
    private static final double MAX_DIFFICULTY_MATCH = 0.95;
    private static final double DIFFICULTY_GAP_PENALTY = 0.35;
    private static final double MIN_DIFFICULTY_MATCH = 0.25;
    private static final int[] PROGRESSIVE_QUOTAS = {2, 2, 1};

    /** 根据近 30 天提交估计当前应练的难度。较新的提交权重更高，14 天衰减一半。 */
    public DifficultyProfile buildDifficultyProfile(List<RecentSubmissionRow> submissions, LocalDateTime now) {
        double evidenceWeight = 0;
        double passedWeight = 0;
        double weightedDifficulty = 0;
        int included = 0;
        for (RecentSubmissionRow submission : submissions) {
            if (submission == null || submission.getCreateTime() == null || submission.getStatus() == null) continue;
            double ageDays = Math.max(0, Duration.between(submission.getCreateTime(), now).toMinutes() / 1440.0);
            if (ageDays > RECENT_WINDOW_DAYS) continue;
            int difficulty = normalizeDifficulty(submission.getDifficulty());
            double weight = Math.pow(0.5, ageDays / RECENCY_HALF_LIFE_DAYS);
            evidenceWeight += weight;
            weightedDifficulty += weight * difficulty;
            if ("AC".equals(submission.getStatus())) passedWeight += weight;
            included++;
        }

        double weightedPassRate = evidenceWeight == 0 ? 0 : passedWeight / evidenceWeight;
        int target = 1;
        String summary;
        if (evidenceWeight < MIN_EVIDENCE_WEIGHT) {
            summary = "近期有效练习较少，先从简单题开始，建立稳定的做题节奏。";
        } else {
            double averageDifficulty = weightedDifficulty / evidenceWeight;
            if (weightedPassRate >= HIGH_PASS_RATE) {
                target = Math.round((float) averageDifficulty) + 1;
            } else if (weightedPassRate >= LOW_PASS_RATE) {
                target = Math.round((float) averageDifficulty);
            } else {
                target = Math.round((float) averageDifficulty) - 1;
            }
            target = normalizeDifficulty(target);
            String performance = weightedPassRate >= HIGH_PASS_RATE ? "近期掌握较好"
                : weightedPassRate < LOW_PASS_RATE ? "近期正确率偏低" : "近期表现较稳定";
            summary = String.format(Locale.ROOT, "%s，近期加权通过率 %.1f%%，当前建议练习%s难度。",
                performance, weightedPassRate * 100, difficultyLabel(target));
        }

        return new DifficultyProfile(target, difficultyLabel(target), included, round1(weightedPassRate * 100),
            round3(evidenceWeight), summary);
    }

    /**
     * 知识点匹配按薄弱程度直接计分，不再用本轮最弱知识点做归一化分母；
     * 覆盖其他重点知识点只提供小幅加成。难度匹配最高为 95 分，每偏离目标一档减 35 分。
     * 两个维度都保留余量，避免不同题目普遍显示为 100%。
     */
    public List<ScoredCandidate> score(List<CandidateInput> candidates, List<FocusTarget> focusTargets,
                                       DifficultyProfile profile) {
        ActiveWeights weights = activeWeights(!focusTargets.isEmpty());
        List<ScoredCandidate> scored = new ArrayList<>(candidates.size());
        for (CandidateInput candidate : candidates) {
            List<FocusTarget> matched = focusTargets.stream()
                .filter(target -> candidate.tagIds().contains(target.tagId()))
                .sorted(Comparator.comparingDouble(FocusTarget::priorityScore).reversed()
                    .thenComparingDouble(FocusTarget::passRate).thenComparingLong(FocusTarget::tagId))
                .toList();
            double knowledgeMatch = 0;
            if (!matched.isEmpty()) {
                double primaryStrength = clamp01(matched.get(0).priorityScore() / 100.0);
                double coverageBonus = 0;
                for (int index = 1; index < matched.size(); index++) {
                    coverageBonus += clamp01(matched.get(index).priorityScore() / 100.0)
                        * SECONDARY_COVERAGE_BONUS;
                }
                knowledgeMatch = Math.min(MAX_KNOWLEDGE_MATCH, primaryStrength + coverageBonus);
            }
            int difficultyGap = Math.abs(normalizeDifficulty(candidate.difficulty()) - profile.targetDifficulty());
            double difficultyMatch = Math.max(MIN_DIFFICULTY_MATCH,
                MAX_DIFFICULTY_MATCH - difficultyGap * DIFFICULTY_GAP_PENALTY);
            double total = weights.knowledge() * knowledgeMatch + weights.difficulty() * difficultyMatch;
            scored.add(new ScoredCandidate(candidate, matched, round1(knowledgeMatch * 100),
                round1(difficultyMatch * 100), null, round1(total * 100), weights));
        }
        scored.sort(Comparator.comparingDouble(ScoredCandidate::totalScore).reversed()
            .thenComparingInt(item -> Math.abs(normalizeDifficulty(item.candidate().difficulty()) - profile.targetDifficulty()))
            .thenComparingLong(item -> item.candidate().problemId()));
        return List.copyOf(scored);
    }

    /**
     * 5 道题默认按 2 简单、2 中等、1 困难分配；某个阶段题量不足时，
     * 从其他剩余题目中优先选择距离当前目标难度最近的题补齐。最终始终按难度升序展示。
     */
    public List<ScoredCandidate> selectProgressive(List<ScoredCandidate> ranked, DifficultyProfile profile) {
        List<List<ScoredCandidate>> buckets = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (ScoredCandidate candidate : ranked) {
            buckets.get(normalizeDifficulty(candidate.candidate().difficulty()) - 1).add(candidate);
        }
        Comparator<ScoredCandidate> withinStage = Comparator.comparingDouble(ScoredCandidate::totalScore).reversed()
            .thenComparingLong(item -> item.candidate().problemId());
        for (List<ScoredCandidate> bucket : buckets) bucket.sort(withinStage);

        int[] nextIndex = new int[4];
        List<ScoredCandidate> selected = new ArrayList<>(RESULT_LIMIT);
        for (int difficulty = 1; difficulty <= 3; difficulty++) {
            List<ScoredCandidate> bucket = buckets.get(difficulty - 1);
            int take = Math.min(PROGRESSIVE_QUOTAS[difficulty - 1], bucket.size());
            for (int index = 0; index < take; index++) selected.add(bucket.get(index));
            nextIndex[difficulty] = take;
        }

        int target = normalizeDifficulty(profile.targetDifficulty());
        while (selected.size() < RESULT_LIMIT) {
            int bestDifficulty = 0;
            int bestGap = Integer.MAX_VALUE;
            for (int difficulty = 1; difficulty <= 3; difficulty++) {
                if (nextIndex[difficulty] >= buckets.get(difficulty - 1).size()) continue;
                int gap = Math.abs(difficulty - target);
                if (gap < bestGap || (gap == bestGap && (bestDifficulty == 0 || difficulty < bestDifficulty))) {
                    bestDifficulty = difficulty;
                    bestGap = gap;
                }
            }
            if (bestDifficulty == 0) break;
            selected.add(buckets.get(bestDifficulty - 1).get(nextIndex[bestDifficulty]));
            nextIndex[bestDifficulty]++;
        }

        Comparator<ScoredCandidate> progressionOrder = Comparator.comparingInt(
            (ScoredCandidate item) -> normalizeDifficulty(item.candidate().difficulty())).thenComparing(withinStage);
        selected.sort(progressionOrder);
        return List.copyOf(selected);
    }

    public ActiveWeights activeWeights(boolean hasKnowledgeTargets) {
        if (!hasKnowledgeTargets) return new ActiveWeights(0, 1, 0);
        double activeRawWeight = KNOWLEDGE_WEIGHT + DIFFICULTY_WEIGHT;
        return new ActiveWeights(round3(KNOWLEDGE_WEIGHT / activeRawWeight),
            round3(DIFFICULTY_WEIGHT / activeRawWeight), 0);
    }

    public static int normalizeDifficulty(Integer difficulty) {
        if (difficulty == null) return 1;
        return Math.max(1, Math.min(3, difficulty));
    }

    public static String difficultyLabel(int difficulty) {
        return switch (normalizeDifficulty(difficulty)) {
            case 1 -> "简单";
            case 2 -> "中等";
            default -> "困难";
        };
    }

    private static double clamp01(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static double round3(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    public record FocusTarget(long tagId, String tagName, double passRate, int practicedProblems,
                              int passedProblems, int recentAiDiagnoses, String dominantErrorType,
                              String dominantErrorTypeLabel, double priorityScore) {
    }

    public record CandidateInput(long problemId, Integer problemNo, String title, int difficulty,
                                 Set<Long> tagIds, List<String> knowledgePoints) {
        public CandidateInput {
            tagIds = Set.copyOf(new LinkedHashSet<>(tagIds));
            knowledgePoints = List.copyOf(knowledgePoints);
        }
    }

    public record DifficultyProfile(int targetDifficulty, String targetDifficultyLabel, int recentSubmissionCount,
                                    double recentWeightedPassRate, double evidenceWeight, String summary) {
    }

    public record ActiveWeights(double knowledge, double difficulty, double errorType) {
    }

    public record ScoredCandidate(CandidateInput candidate, List<FocusTarget> matchedTargets,
                                  double knowledgeMatchScore, double difficultyMatchScore,
                                  Double errorTypeMatchScore, double totalScore, ActiveWeights weights) {
    }
}

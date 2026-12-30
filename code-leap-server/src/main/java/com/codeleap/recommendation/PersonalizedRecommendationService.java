package com.codeleap.recommendation;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.codeleap.diagnosis.AiDiagnosisCategory;
import com.codeleap.recommendation.RecommendationScoringService.ActiveWeights;
import com.codeleap.recommendation.RecommendationScoringService.CandidateInput;
import com.codeleap.recommendation.RecommendationScoringService.DifficultyProfile;
import com.codeleap.recommendation.RecommendationScoringService.FocusTarget;
import com.codeleap.recommendation.RecommendationScoringService.ScoredCandidate;

/** 每次读取都从 MySQL 事实重算，不缓存结果，因此新提交在下次打开页面时立即生效。 */
@Service
public class PersonalizedRecommendationService {
    private static final int FOCUS_LIMIT = 5;
    private static final int RECENT_DAYS = 30;
    private static final double MASTERED_PASS_RATE = 80.0;

    private final RecommendationMapper mapper;
    private final RecommendationScoringService scoringService;

    public PersonalizedRecommendationService(RecommendationMapper mapper,
                                             RecommendationScoringService scoringService) {
        this.mapper = mapper;
        this.scoringService = scoringService;
    }

    public RecommendationResultVO recommend(long userId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = now.minusDays(RECENT_DAYS);
        List<KnowledgeMasteryRow> mastery = mapper.selectKnowledgeMastery(userId);
        List<RecentAiErrorRow> aiErrors = mapper.selectRecentAiErrors(userId, since, now);
        List<FocusTarget> focusTargets = buildFocusTargets(mastery, aiErrors);
        DifficultyProfile profile = scoringService.buildDifficultyProfile(
            mapper.selectRecentSubmissions(userId, since, now), now);

        boolean coldStart = mastery.isEmpty();
        List<RecommendationCandidateRow> rows;
        if (coldStart) {
            rows = mapper.selectStarterCandidates(userId);
        } else if (focusTargets.isEmpty()) {
            rows = List.of();
        } else {
            rows = mapper.selectCandidates(userId, focusTargets.stream().map(FocusTarget::tagId).toList());
        }

        List<CandidateInput> candidates = aggregateCandidates(rows);
        boolean knowledgeScoringEnabled = !focusTargets.isEmpty();
        List<ScoredCandidate> scored = scoringService.score(candidates, focusTargets, profile);
        List<RecommendedProblemVO> recommendations = scoringService.selectProgressive(scored, profile).stream()
            .map(item -> toVO(item, profile, coldStart))
            .toList();

        ActiveWeights active = scoringService.activeWeights(knowledgeScoringEnabled);
        String message;
        if (coldStart) {
            message = recommendations.isEmpty()
                ? "题库里暂时没有可推荐的已发布编程题，请先浏览题库或稍后再来。"
                : "还没有学情记录，先从简单题开始；完成练习后，推荐会按你的知识点表现重新计算。";
        } else if (focusTargets.isEmpty()) {
            message = "当前已练习知识点的通过率均已达到 80%，暂时没有需要重点巩固的题目。";
        } else if (recommendations.isEmpty()) {
            message = "当前没有同时满足已发布、关联薄弱知识点且尚未通过的题目。";
        } else {
            message = "已按当前薄弱知识点与近期做题表现完成本轮推荐。";
        }

        return new RecommendationResultVO(now,
            knowledgeScoringEnabled ? "KNOWLEDGE_AND_DIFFICULTY" : coldStart ? "DIFFICULTY_ONLY" : "NO_ELIGIBLE_TARGET",
            knowledgeScoringEnabled ? "知识点 + 难度" : coldStart ? "难度" : "暂无匹配维度",
            new ScoringWeightsVO(RecommendationScoringService.KNOWLEDGE_WEIGHT,
                RecommendationScoringService.DIFFICULTY_WEIGHT, RecommendationScoringService.ERROR_TYPE_WEIGHT),
            new ScoringWeightsVO(active.knowledge(), active.difficulty(), active.errorType()),
            new DifficultyProfileVO(profile.targetDifficulty(), profile.targetDifficultyLabel(),
                profile.recentSubmissionCount(), profile.recentWeightedPassRate(), profile.summary()),
            focusTargets.stream().map(this::toVO).toList(),
            recommendations,
            message, RecommendationResultVO.CURRENT_ALGORITHM_VERSION);
    }

    /** 薄弱程度由通过率决定，近期有效的 AI 归因提供至多 15 分的优先级修正。 */
    private List<FocusTarget> buildFocusTargets(List<KnowledgeMasteryRow> mastery, List<RecentAiErrorRow> aiErrors) {
        Map<String, AiEvidence> aiByTag = new LinkedHashMap<>();
        for (RecentAiErrorRow row : aiErrors) {
            if (row.getTagName() == null || row.getResultId() == null) continue;
            aiByTag.computeIfAbsent(normalizeTagName(row.getTagName()), ignored -> new AiEvidence()).add(row);
        }

        List<FocusTarget> targets = new ArrayList<>();
        for (KnowledgeMasteryRow row : mastery) {
            int practiced = Math.max(0, value(row.getPracticedProblems()));
            if (practiced == 0) continue;
            int passed = Math.min(practiced, Math.max(0, value(row.getPassedProblems())));
            double passRate = passed * 100.0 / practiced;
            if (passRate >= MASTERED_PASS_RATE) continue;
            AiEvidence ai = aiByTag.get(normalizeTagName(row.getTagName()));
            int aiCount = ai == null ? 0 : ai.resultIds.size();
            double priority = (100.0 - passRate) + Math.min(15.0, aiCount * 5.0);
            String category = ai == null ? null : ai.dominantCategory();
            targets.add(new FocusTarget(row.getTagId(), row.getTagName(), round1(passRate), practiced, passed,
                aiCount, category, categoryLabel(category), round1(priority)));
        }
        return targets.stream()
            .sorted(Comparator.comparingDouble(FocusTarget::priorityScore).reversed()
                .thenComparingDouble(FocusTarget::passRate).thenComparingLong(FocusTarget::tagId))
            .limit(FOCUS_LIMIT)
            .toList();
    }

    private List<CandidateInput> aggregateCandidates(List<RecommendationCandidateRow> rows) {
        Map<Long, CandidateBuilder> byProblem = new LinkedHashMap<>();
        for (RecommendationCandidateRow row : rows) {
            if (row.getProblemId() == null) continue;
            CandidateBuilder builder = byProblem.computeIfAbsent(row.getProblemId(), ignored -> new CandidateBuilder(row));
            if (row.getTagId() != null) {
                builder.tagIds.add(row.getTagId());
                builder.knowledgePoints.add(row.getTagName());
            }
        }
        return byProblem.values().stream().map(CandidateBuilder::build).toList();
    }

    private RecommendedProblemVO toVO(ScoredCandidate scored, DifficultyProfile profile, boolean coldStart) {
        CandidateInput candidate = scored.candidate();
        List<String> matchedNames = scored.matchedTargets().stream().map(FocusTarget::tagName).toList();
        return new RecommendedProblemVO(candidate.problemId(), candidate.problemNo(), candidate.title(),
            candidate.difficulty(), RecommendationScoringService.difficultyLabel(candidate.difficulty()),
            candidate.knowledgePoints(), matchedNames, scored.totalScore(), scored.knowledgeMatchScore(),
            scored.difficultyMatchScore(), scored.errorTypeMatchScore(),
            buildReason(scored, profile, coldStart));
    }

    /** 推荐理由完全由已经参与评分的本地事实拼装，后续可替换表达而不影响排序。 */
    private String buildReason(ScoredCandidate scored, DifficultyProfile profile, boolean coldStart) {
        if (coldStart) {
            int candidateDifficulty = scored.candidate().difficulty();
            if (candidateDifficulty == profile.targetDifficulty()) {
                return "你还没有可用的知识点学情，先从" + profile.targetDifficultyLabel()
                    + "难度开始，完成后推荐会更贴合你。";
            }
            if (candidateDifficulty > profile.targetDifficulty()) {
                return "你还没有可用的知识点学情，这道" + RecommendationScoringService.difficultyLabel(candidateDifficulty)
                    + "题适合在简单题之后逐步挑战。";
            }
            return "你还没有可用的知识点学情，这道简单题适合先熟悉题型和建立做题节奏。";
        }
        FocusTarget primary = scored.matchedTargets().get(0);
        StringBuilder reason = new StringBuilder();
        reason.append("你在「").append(primary.tagName()).append("」的通过率为 ")
            .append(String.format(Locale.ROOT, "%.1f%%", primary.passRate()))
            .append("（").append(primary.passedProblems()).append("/").append(primary.practicedProblems())
            .append("），这是本轮优先巩固的知识点。");
        if (primary.recentAiDiagnoses() > 0 && primary.dominantErrorTypeLabel() != null) {
            reason.append("近期有 ").append(primary.recentAiDiagnoses())
                .append(" 次 AI 归因指向该知识点，主要问题为")
                .append(primary.dominantErrorTypeLabel()).append("。");
        }
        if (scored.matchedTargets().size() > 1) {
            reason.append("本题还覆盖薄弱知识点「")
                .append(scored.matchedTargets().get(1).tagName()).append("」。");
        }
        int gap = scored.candidate().difficulty() - profile.targetDifficulty();
        if (gap == 0) {
            reason.append("题目难度与你当前建议的").append(profile.targetDifficultyLabel()).append("难度一致。");
        } else {
            reason.append("题目为").append(RecommendationScoringService.difficultyLabel(scored.candidate().difficulty()))
                .append("难度，")
                .append(gap > 0 ? "高于当前建议，可作为进阶尝试。" : "低于当前建议，适合先巩固手感和正确率。");
        }
        return reason.toString();
    }

    private FocusPointVO toVO(FocusTarget target) {
        return new FocusPointVO(target.tagId(), target.tagName(), target.passRate(), target.practicedProblems(),
            target.passedProblems(), target.recentAiDiagnoses(), target.dominantErrorType(),
            target.dominantErrorTypeLabel(), target.priorityScore());
    }

    private static String categoryLabel(String category) {
        if (category == null) return null;
        return switch (AiDiagnosisCategory.valueOf(category)) {
            case SYNTAX_ERROR -> "语法错误";
            case LOGIC_ERROR -> "逻辑错误";
            case BOUNDARY_ERROR -> "边界错误";
            case ALGORITHM_ERROR -> "算法思路错误";
            case PERFORMANCE_ERROR -> "性能问题";
            case INPUT_OUTPUT_ERROR -> "输入输出错误";
        };
    }

    private static int value(Long value) {
        return value == null ? 0 : Math.toIntExact(value);
    }

    /** AI 标签是名称快照；用与数据库排序规则无关的方式处理大小写、全半角与首尾空格。 */
    private static String normalizeTagName(String tagName) {
        if (tagName == null) return "";
        return Normalizer.normalize(tagName, Normalizer.Form.NFKC).strip().toLowerCase(Locale.ROOT);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private static final class AiEvidence {
        private final Set<Long> resultIds = new LinkedHashSet<>();
        private final Map<AiDiagnosisCategory, Integer> categories = new EnumMap<>(AiDiagnosisCategory.class);

        private void add(RecentAiErrorRow row) {
            if (!resultIds.add(row.getResultId())) return;
            try {
                AiDiagnosisCategory category = AiDiagnosisCategory.valueOf(row.getPrimaryCategory());
                categories.merge(category, 1, Integer::sum);
            } catch (IllegalArgumentException ignored) {
                // 未知的新分类仍算一次有效归因，但不猜测其中文名称。
            }
        }

        private String dominantCategory() {
            return categories.entrySet().stream()
                .max(Comparator.<Map.Entry<AiDiagnosisCategory, Integer>>comparingInt(Map.Entry::getValue)
                    .thenComparing(entry -> entry.getKey().ordinal(), Comparator.reverseOrder()))
                .map(entry -> entry.getKey().name()).orElse(null);
        }
    }

    private static final class CandidateBuilder {
        private final RecommendationCandidateRow first;
        private final Set<Long> tagIds = new LinkedHashSet<>();
        private final Set<String> knowledgePoints = new LinkedHashSet<>();

        private CandidateBuilder(RecommendationCandidateRow first) {
            this.first = first;
        }

        private CandidateInput build() {
            return new CandidateInput(first.getProblemId(), first.getProblemNo(), first.getTitle(),
                RecommendationScoringService.normalizeDifficulty(first.getDifficulty()), tagIds,
                new ArrayList<>(knowledgePoints));
        }
    }
}

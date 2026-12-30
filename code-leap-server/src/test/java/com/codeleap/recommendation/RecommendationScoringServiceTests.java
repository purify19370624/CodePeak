package com.codeleap.recommendation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.codeleap.recommendation.RecommendationScoringService.CandidateInput;
import com.codeleap.recommendation.RecommendationScoringService.DifficultyProfile;
import com.codeleap.recommendation.RecommendationScoringService.FocusTarget;

class RecommendationScoringServiceTests {
    private final RecommendationScoringService scorer = new RecommendationScoringService();
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 27, 12, 0);

    @Test
    void buildsDifficultyTargetFromRecentWeightedPerformance() {
        assertEquals(1, profile(List.of()).targetDifficulty());

        DifficultyProfile easySuccess = profile(List.of(submission(1, "AC", now.minusHours(2))));
        assertEquals(2, easySuccess.targetDifficulty());
        assertEquals(100.0, easySuccess.recentWeightedPassRate());

        DifficultyProfile hardFailure = profile(List.of(submission(3, "WA", now.minusHours(2))));
        assertEquals(2, hardFailure.targetDifficulty());
        assertEquals(0.0, hardFailure.recentWeightedPassRate());

        DifficultyProfile oldResult = profile(List.of(submission(2, "AC", now.minusDays(31))));
        assertEquals(1, oldResult.targetDifficulty());
        assertEquals(0, oldResult.recentSubmissionCount());
    }

    @Test
    void appliesConfiguredWeightsAfterNormalizingAvailableDimensions() {
        RecommendationScoringService.ActiveWeights weights = scorer.activeWeights(true);
        assertEquals(0.625, weights.knowledge());
        assertEquals(0.375, weights.difficulty());
        assertEquals(0.0, weights.errorType());

        FocusTarget focus = new FocusTarget(7, "二分查找", 50.0, 4, 2, 2,
            "BOUNDARY_ERROR", "边界错误", 60.0);
        DifficultyProfile medium = new DifficultyProfile(2, "中等", 3, 100, 3, "");
        var result = scorer.score(List.of(
            candidate(11, 2, Set.of(7L)),
            candidate(12, 3, Set.of(7L)),
            candidate(13, 2, Set.of(99L))), List.of(focus), medium);

        assertEquals(11, result.get(0).candidate().problemId());
        assertEquals(60.0, result.get(0).knowledgeMatchScore());
        assertEquals(95.0, result.get(0).difficultyMatchScore());
        assertNull(result.get(0).errorTypeMatchScore());
        assertEquals(73.1, result.get(0).totalScore());
        assertEquals(12, result.get(1).candidate().problemId());
        assertEquals(60.0, result.get(1).totalScore());
        assertEquals(35.6, result.get(2).totalScore());
        assertTrue(result.stream().allMatch(item -> item.totalScore() < 100.0));
        assertEquals(1.0, scorer.activeWeights(false).difficulty());
    }

    @Test
    void prefersTheWeakestPointAndRewardsCoverage() {
        FocusTarget weakest = new FocusTarget(1, "图论", 20.0, 5, 1, 0, null, null, 80.0);
        FocusTarget secondary = new FocusTarget(2, "动态规划", 60.0, 5, 3, 0, null, null, 40.0);
        DifficultyProfile easy = new DifficultyProfile(1, "简单", 1, 100, 1, "");

        var result = scorer.score(List.of(
            candidate(21, 1, Set.of(2L)),
            candidate(22, 1, Set.of(1L, 2L))), List.of(weakest, secondary), easy);

        assertEquals(22, result.get(0).candidate().problemId());
        assertEquals(82.0, result.get(0).knowledgeMatchScore());
        assertEquals(86.9, result.get(0).totalScore());
        assertEquals(2, result.get(0).matchedTargets().size());
        assertEquals(40.0, result.get(1).knowledgeMatchScore());
    }

    @Test
    void arrangesRecommendationsFromEasyToHardAndFillsEachStageByScore() {
        FocusTarget focus = new FocusTarget(7, "二分查找", 40.0, 5, 2, 0,
            null, null, 60.0);
        DifficultyProfile medium = new DifficultyProfile(2, "中等", 3, 80, 3, "");
        var scored = scorer.score(List.of(
            candidate(31, 3, Set.of(7L)),
            candidate(23, 2, Set.of(7L)),
            candidate(12, 1, Set.of(7L)),
            candidate(21, 2, Set.of(7L)),
            candidate(13, 1, Set.of(7L)),
            candidate(22, 2, Set.of(7L)),
            candidate(11, 1, Set.of(7L))), List.of(focus), medium);

        var selected = scorer.selectProgressive(scored, medium);

        assertEquals(List.of(11L, 12L, 21L, 22L, 31L),
            selected.stream().map(item -> item.candidate().problemId()).toList());
        assertEquals(List.of(1, 1, 2, 2, 3),
            selected.stream().map(item -> item.candidate().difficulty()).toList());
    }

    private DifficultyProfile profile(List<RecentSubmissionRow> submissions) {
        return scorer.buildDifficultyProfile(submissions, now);
    }

    private RecentSubmissionRow submission(int difficulty, String status, LocalDateTime createTime) {
        RecentSubmissionRow row = new RecentSubmissionRow();
        row.setId((long) difficulty);
        row.setProblemId((long) difficulty);
        row.setDifficulty(difficulty);
        row.setStatus(status);
        row.setCreateTime(createTime);
        return row;
    }

    private CandidateInput candidate(long id, int difficulty, Set<Long> tags) {
        return new CandidateInput(id, (int) id, "题目" + id, difficulty, tags, List.of("标签"));
    }
}

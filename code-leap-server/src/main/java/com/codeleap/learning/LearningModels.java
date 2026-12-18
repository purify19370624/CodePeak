package com.codeleap.learning;

import java.time.LocalDateTime;
import java.util.List;

public final class LearningModels {

    private LearningModels() {
    }

    public record DiagnosisVO(
        String category,
        String title,
        String summary,
        String suggestion,
        String nextAction,
        Integer failedCaseNo,
        String confidence
    ) {
    }

    public record HintVO(int level, String content) {
    }

    public record NextProblemVO(Long id, String title, Integer difficulty, String reason) {
    }

    public record ProblemLearningVO(
        Long problemId,
        String masteryStatus,
        int totalAttempts,
        int completedAttempts,
        int failedAttempts,
        boolean accepted,
        Long latestSubmissionId,
        String latestStatus,
        DiagnosisVO diagnosis,
        int hintCount,
        int availableHintCount,
        boolean referenceUnlocked,
        String nextAction,
        LocalDateTime nextReviewAt,
        NextProblemVO nextProblem,
        List<Integer> viewedHintLevels
    ) {
    }

    public record RecentDiagnosisVO(
        Long submissionId,
        Long problemId,
        String problemTitle,
        String submissionStatus,
        LocalDateTime createTime,
        DiagnosisVO diagnosis
    ) {
    }

    public record DashboardVO(
        int totalStudied,
        int mastered,
        int needsReview,
        int learning,
        List<RecentDiagnosisVO> recentDiagnoses,
        List<NextProblemVO> nextProblems
    ) {
    }
}

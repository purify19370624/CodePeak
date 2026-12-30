package com.codeleap.diagnosis;

import java.util.Set;

import com.codeleap.judge.JudgeStatus;

public final class AiDiagnosisEligibility {
    private static final Set<String> ELIGIBLE = Set.of(
        JudgeStatus.WA.name(), JudgeStatus.TLE.name(), JudgeStatus.MLE.name(), JudgeStatus.OLE.name(),
        JudgeStatus.RE.name(), JudgeStatus.CE.name());

    private AiDiagnosisEligibility() {
    }

    public static boolean accepts(String status) {
        return status != null && ELIGIBLE.contains(status);
    }
}

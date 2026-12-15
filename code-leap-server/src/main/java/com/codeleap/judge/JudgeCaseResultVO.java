package com.codeleap.judge;

public record JudgeCaseResultVO(
    Integer caseNo,
    String status,
    Integer timeUsedMs,
    Integer memoryUsedKb,
    String message
) {

    public static JudgeCaseResultVO of(JudgeCaseResult result) {
        return new JudgeCaseResultVO(result.getCaseNo(), result.getStatus(), result.getTimeUsedMs(),
            result.getMemoryUsedKb(), result.getMessage());
    }
}

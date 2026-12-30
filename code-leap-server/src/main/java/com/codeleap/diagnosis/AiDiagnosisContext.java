package com.codeleap.diagnosis;

import java.util.List;

public record AiDiagnosisContext(String title, String description, String inputRequirements,
                                 String outputRequirements, String publicSampleInput,
                                 String publicSampleOutput, List<String> knowledgeTags,
                                 String language, String judgeStatus, int timeUsedMs,
                                 int memoryUsedKb, int timeLimitMs, int memoryLimitMb,
                                 String safeErrorSummary, List<CaseSummary> caseResults,
                                 List<NumberedCode> code) {
    public record CaseSummary(Integer caseNo, String status, Integer timeUsedMs, Integer memoryUsedKb) {
    }
    public record NumberedCode(int lineStart, String text, List<Integer> omittedRanges) {
    }
}

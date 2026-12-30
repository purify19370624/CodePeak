package com.codeleap.diagnosis;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiDiagnosisResult(AiDiagnosisCategory primaryCategory, String summary, String analysis,
                                AiDiagnosisEvidenceSufficiency evidenceSufficiency,
                                List<Evidence> evidence, List<String> suggestions, String likelyCause) {
    public record Evidence(Integer lineStart, Integer lineEnd, String explanation) {
    }
}

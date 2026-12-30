package com.codeleap.diagnosis;

import java.util.List;

/** 模型唯一允许生成的字段；旧结果中的 likelyCause 只用于兼容读取。 */
public record AiDiagnosisModelResult(AiDiagnosisCategory primaryCategory, String summary, String analysis,
                                     AiDiagnosisEvidenceSufficiency evidenceSufficiency,
                                     List<AiDiagnosisResult.Evidence> evidence, List<String> suggestions) {
}

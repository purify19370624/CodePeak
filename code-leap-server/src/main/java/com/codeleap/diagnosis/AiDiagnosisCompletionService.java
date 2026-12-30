package com.codeleap.diagnosis;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.codeleap.recommendation.RecommendationChangeMarker;

@Service
public class AiDiagnosisCompletionService {
    private final AiDiagnosisTaskMapper taskMapper;
    private final AiDiagnosisResultMapper resultMapper;
    private final RecommendationChangeMarker recommendationChangeMarker;

    public AiDiagnosisCompletionService(AiDiagnosisTaskMapper taskMapper,
                                        AiDiagnosisResultMapper resultMapper,
                                        RecommendationChangeMarker recommendationChangeMarker) {
        this.taskMapper = taskMapper;
        this.resultMapper = resultMapper;
        this.recommendationChangeMarker = recommendationChangeMarker;
    }

    @Transactional
    public boolean complete(AiDiagnosisTask task, String owner, int attempt, AiDiagnosisContext context,
                            AiDiagnosisResult result, String resultJson, String promptVersion,
                            String modelName, String schemaVersion, LocalDateTime now) {
        if (taskMapper.complete(task.getId(), owner, attempt, resultJson, now) != 1) {
            return false;
        }
        AiDiagnosisResultRecord record = new AiDiagnosisResultRecord();
        record.setTaskId(task.getId());
        record.setSubmissionId(task.getSubmissionId());
        record.setUserId(task.getUserId());
        record.setPrimaryCategory(result.primaryCategory().name());
        record.setEvidenceSufficiency(result.evidenceSufficiency().name());
        record.setResultJson(resultJson);
        record.setPromptVersion(promptVersion);
        record.setModelName(modelName);
        record.setSchemaVersion(schemaVersion);
        record.setCreateTime(now);
        resultMapper.insert(record);
        for (String tag : context.knowledgeTags().stream().distinct().limit(30).toList()) {
            if (tag != null && !tag.isBlank()) {
                resultMapper.insertTag(record.getId(), tag, now);
            }
        }
        if (result.evidenceSufficiency() == AiDiagnosisEvidenceSufficiency.SUFFICIENT) {
            recommendationChangeMarker.markChanged(task.getUserId());
        }
        return true;
    }
}

package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.common.BizException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 仅聚合证据充分的诊断，供薄弱知识点分析和推荐功能读取。 */
@Service
public class AiDiagnosisInsightService {
    private final AiDiagnosisResultMapper mapper;

    public AiDiagnosisInsightService(AiDiagnosisResultMapper mapper) {
        this.mapper = mapper;
    }

    public List<AiDiagnosisCountRow> categories(Long userId, LocalDateTime start, LocalDateTime end) {
        validate(start, end);
        return mapper.countByCategory(userId, start, end);
    }

    public List<AiDiagnosisCountRow> knowledgeTags(Long userId, LocalDateTime start, LocalDateTime end) {
        validate(start, end);
        return mapper.countByKnowledgeTag(userId, start, end);
    }

    private static void validate(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null || !start.isBefore(end)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "统计时间范围无效");
        }
    }
}

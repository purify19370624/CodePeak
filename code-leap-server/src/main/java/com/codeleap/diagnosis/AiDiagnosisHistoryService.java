package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import com.codeleap.common.PageResult;
import com.codeleap.common.BizException;

import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

@Service
public class AiDiagnosisHistoryService {
    private final AiDiagnosisHistoryMapper mapper;
    private final ObjectMapper objectMapper;

    public AiDiagnosisHistoryService(AiDiagnosisHistoryMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    public PageResult<HistoryVO> page(Long userId, int pageNum, int pageSize,
                                      LocalDateTime startTime, LocalDateTime endTime, String keyword) {
        int current = Math.max(1, pageNum);
        int size = Math.min(50, Math.max(1, pageSize));
        if (startTime != null && endTime != null && startTime.isAfter(endTime)) {
            throw new BizException(HttpStatus.BAD_REQUEST, "开始时间不能晚于结束时间");
        }
        String pattern = keyword == null || keyword.isBlank() ? null
            : "%" + escape(keyword.strip().toLowerCase(Locale.ROOT)) + "%";
        long total = mapper.count(userId, startTime, endTime, pattern);
        List<HistoryVO> records = mapper.selectPage(userId, startTime, endTime, pattern, size,
                (current - 1) * size)
            .stream().map(row -> new HistoryVO(row.getSubmissionId(), row.getProblemId(),
                row.getProblemTitle(), row.getJudgeStatus(), row.getCreateTime(), row.getTaskStatus(),
                result(row.getResultJson()), row.getAttemptCount(), row.getMaxAttempts(),
                retrying(row), failedMessage(row))).toList();
        long pages = total == 0 ? 0 : (total + size - 1) / size;
        return new PageResult<>(records, total, size, current, pages);
    }

    private AiDiagnosisResult result(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, AiDiagnosisResult.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean retrying(AiDiagnosisHistoryRow row) {
        return "RETRY_WAIT".equals(row.getTaskStatus());
    }

    private static String failedMessage(AiDiagnosisHistoryRow row) {
        if (!"FAILED".equals(row.getTaskStatus())) return null;
        return row.getErrorMessage() == null ? "诊断暂时不可用" : row.getErrorMessage();
    }

    private static String escape(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    public record HistoryVO(Long submissionId, Long problemId, String problemTitle, String submissionStatus,
                            LocalDateTime createTime, String taskStatus, String diagnosisStatus,
                            AiDiagnosisResult diagnosis, Integer attemptCount, Integer maxAttempts,
                            boolean retrying, String message) {
        public HistoryVO(Long submissionId, Long problemId, String problemTitle, String submissionStatus,
                         LocalDateTime createTime, String taskStatus, AiDiagnosisResult diagnosis,
                         Integer attemptCount, Integer maxAttempts, boolean retrying, String message) {
            this(submissionId, problemId, problemTitle, submissionStatus, createTime,
                taskStatus == null ? "NONE" : taskStatus, taskStatus == null ? "NONE" : taskStatus,
                diagnosis, attemptCount, maxAttempts, retrying, message);
        }
    }
}

package com.codeleap.analytics;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.codeleap.common.BizException;
import com.codeleap.diagnosis.AiDiagnosisCountRow;
import com.codeleap.diagnosis.AiDiagnosisInsightService;
import com.mybatisflex.core.query.QueryWrapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class LearningAiAnalysisService {
    private static final Logger log = LoggerFactory.getLogger(LearningAiAnalysisService.class);
    private final LearningAnalyticsService analyticsService;
    private final AiDiagnosisInsightService diagnosisInsightService;
    private final LearningAnalysisModelClient modelClient;
    private final LearningAiAnalysisRecordMapper recordMapper;
    private final ObjectMapper objectMapper;

    public LearningAiAnalysisService(LearningAnalyticsService analyticsService,
                                     AiDiagnosisInsightService diagnosisInsightService,
                                     LearningAnalysisModelClient modelClient,
                                     LearningAiAnalysisRecordMapper recordMapper, ObjectMapper objectMapper) {
        this.analyticsService = analyticsService;
        this.diagnosisInsightService = diagnosisInsightService;
        this.modelClient = modelClient;
        this.recordMapper = recordMapper;
        this.objectMapper = objectMapper;
    }

    public LearningAiAdviceVO analyze(long userId) {
        LearningAnalyticsVO overview = analyticsService.overview(userId, 14);
        if (overview.summary().totalSubmissions() == 0) {
            throw new BizException(HttpStatus.BAD_REQUEST, "完成至少一次提交后才能生成 AI 学情分析");
        }
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start = end.minusDays(90);
        List<AiDiagnosisCountRow> diagnosisCategories = diagnosisCounts(
            () -> diagnosisInsightService.categories(userId, start, end));
        List<AiDiagnosisCountRow> diagnosisKnowledgeTags = diagnosisCounts(
            () -> diagnosisInsightService.knowledgeTags(userId, start, end));
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("summary", overview.summary());
        context.put("knowledgeMastery", overview.knowledgePoints());
        context.put("errorDistribution", overview.errorDistribution());
        context.put("practiceTrend", overview.practiceTrend());
        context.put("weakKnowledgePoints", overview.knowledgePoints().stream()
            .filter(point -> MasteryLevel.WEAK.name().equals(point.masteryLevel()))
            .map(LearningAnalyticsVO.KnowledgePoint::tagName)
            .toList());
        context.put("diagnosisCategoryCountsLast90Days", diagnosisCategories);
        context.put("diagnosisKnowledgeTagCountsLast90Days", diagnosisKnowledgeTags);
        context.put("scoringRule", "掌握度=题目通过率×70%+首次提交通过率×30%；练习少于3题标记为样本不足");
        try {
            LearningAiAdviceVO advice = modelClient.analyze(objectMapper.writeValueAsString(context));
            return persist(userId, objectMapper.writeValueAsString(context), advice);
        } catch (LearningAnalysisException e) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        } catch (Exception e) {
            throw new BizException(HttpStatus.SERVICE_UNAVAILABLE, "生成 AI 学情分析失败，请稍后重试");
        }
    }

    public List<LearningAiAdviceVO> history(long userId) {
        try {
            return recordMapper.selectListByQuery(QueryWrapper.create()
                    .eq(LearningAiAnalysisRecord::getUserId, userId)
                    .orderBy(LearningAiAnalysisRecord::getCreateTime, false)
                    .orderBy(LearningAiAnalysisRecord::getId, false)
                    .limit(20))
                .stream().map(this::restore).filter(java.util.Objects::nonNull).toList();
        } catch (DataAccessException e) {
            log.warn("AI learning analysis history is unavailable: {}", e.getMessage());
            return List.of();
        }
    }

    public boolean delete(long userId, long recordId) {
        return recordMapper.deleteByQuery(QueryWrapper.create()
                .eq(LearningAiAnalysisRecord::getId, recordId)
                .eq(LearningAiAnalysisRecord::getUserId, userId)) > 0;
    }

    private LearningAiAdviceVO persist(long userId, String snapshotJson, LearningAiAdviceVO advice) {
        LearningAiAnalysisRecord record = new LearningAiAnalysisRecord();
        record.setUserId(userId);
        record.setAnalyticsSnapshotJson(snapshotJson);
        record.setModelName(advice.modelName());
        record.setCreateTime(advice.generatedAt() == null ? LocalDateTime.now() : advice.generatedAt());
        try {
            record.setAnalysisJson(objectMapper.writeValueAsString(advice));
            recordMapper.insertSelective(record);
            return new LearningAiAdviceVO(record.getId(), advice.summary(), advice.priorities(),
                advice.focusPoints(), advice.actionPlan(), advice.modelName(),
                record.getCreateTime());
        } catch (DataAccessException e) {
            log.warn("Unable to persist AI learning analysis for user {}: {}", userId, e.getMessage());
            return advice;
        } catch (Exception e) {
            log.warn("Unable to serialize AI learning analysis for user {}: {}", userId, e.getMessage());
            return advice;
        }
    }

    private LearningAiAdviceVO restore(LearningAiAnalysisRecord record) {
        try {
            LearningAiAdviceVO stored = objectMapper.readValue(record.getAnalysisJson(), LearningAiAdviceVO.class);
            return new LearningAiAdviceVO(record.getId(), stored.summary(),
                stored.priorities() == null ? List.of() : stored.priorities(),
                stored.focusPoints() == null ? List.of() : stored.focusPoints(),
                stored.actionPlan() == null ? List.of() : stored.actionPlan(),
                record.getModelName() == null ? stored.modelName() : record.getModelName(), record.getCreateTime());
        } catch (Exception e) {
            log.warn("Ignoring malformed AI learning analysis record {}", record.getId());
            return null;
        }
    }

    @FunctionalInterface
    private interface DiagnosisCounts {
        List<AiDiagnosisCountRow> load();
    }

    private static List<AiDiagnosisCountRow> diagnosisCounts(DiagnosisCounts counts) {
        try {
            return counts.load();
        } catch (DataAccessException ignored) {
            // Existing AI diagnosis tables are optional during rolling schema upgrades.
            return List.of();
        }
    }
}

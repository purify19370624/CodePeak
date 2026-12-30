package com.codeleap.analytics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.common.BizException;
import com.codeleap.diagnosis.AiDiagnosisCountRow;
import com.codeleap.diagnosis.AiDiagnosisInsightService;
import com.mybatisflex.core.query.QueryWrapper;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

class LearningAiAnalysisServiceTests {
    @Test
    void sendsOnlyBackendComputedStatisticsAndDiagnosisAggregatesToTheModel() {
        LearningAnalyticsService analytics = mock(LearningAnalyticsService.class);
        AiDiagnosisInsightService diagnoses = mock(AiDiagnosisInsightService.class);
        LearningAnalysisModelClient model = mock(LearningAnalysisModelClient.class);
        LearningAiAnalysisRecordMapper records = mock(LearningAiAnalysisRecordMapper.class);
        LearningAnalyticsVO overview = new LearningAnalyticsVO(
            new LearningAnalyticsVO.Summary(3, 1, 5, 1, 33.3, 20.0, 33.3, 4, 2),
            List.of(new LearningAnalyticsVO.KnowledgePoint(7L, "链表", null, 3, 1, 1,
                33.3, 33.3, 33.3, "WEAK", "薄弱", false)),
            List.of(new LearningAnalyticsVO.ErrorType("WA", 4)),
            List.of(new LearningAnalyticsVO.TrendPoint(java.time.LocalDate.now(), 2, 0)));
        when(analytics.overview(9L, 14)).thenReturn(overview);
        AiDiagnosisCountRow categories = new AiDiagnosisCountRow();
        categories.setLabel("BOUNDARY_ERROR");
        categories.setTotal(2L);
        when(diagnoses.categories(org.mockito.ArgumentMatchers.eq(9L), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(List.of(categories));
        when(diagnoses.knowledgeTags(org.mockito.ArgumentMatchers.eq(9L), org.mockito.ArgumentMatchers.any(),
            org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        LearningAiAdviceVO advice = new LearningAiAdviceVO(null, "总体建议",
            List.of(new LearningAiAdviceVO.Priority("先解决链表边界错误", "链表通过率偏低", "复盘最近一道链表错题")),
            List.of(), List.of("完成两道链表题"), "kimi", LocalDateTime.now());
        when(model.analyze(anyString())).thenReturn(advice);
        doAnswer(invocation -> {
            invocation.<LearningAiAnalysisRecord>getArgument(0).setId(42L);
            return 1;
        }).when(records).insertSelective(any(LearningAiAnalysisRecord.class));

        LearningAiAdviceVO result = new LearningAiAnalysisService(
            analytics, diagnoses, model, records, new ObjectMapper()).analyze(9L);

        ArgumentCaptor<String> context = ArgumentCaptor.forClass(String.class);
        verify(model).analyze(context.capture());
        assertTrue(context.getValue().contains("链表"));
        assertTrue(context.getValue().contains("BOUNDARY_ERROR"));
        assertTrue(context.getValue().contains("掌握度=题目通过率×70%+首次提交通过率×30%"));
        assertTrue(result.summary().contains("总体建议"));
        assertEquals(42L, result.id());
    }

    @Test
    void refusesToAskTheModelWhenThereAreNoSubmissions() {
        LearningAnalyticsService analytics = mock(LearningAnalyticsService.class);
        LearningAnalyticsVO empty = new LearningAnalyticsVO(
            new LearningAnalyticsVO.Summary(0, 0, 0, 0, 0, 0, 0, 0, 0),
            List.of(), List.of(), List.of());
        when(analytics.overview(9L, 14)).thenReturn(empty);
        LearningAiAnalysisService service = new LearningAiAnalysisService(analytics,
            mock(AiDiagnosisInsightService.class), mock(LearningAnalysisModelClient.class),
            mock(LearningAiAnalysisRecordMapper.class), new ObjectMapper());

        assertThrows(BizException.class, () -> service.analyze(9L));
    }

    @Test
    void restoresSavedAnalysisRecordsNewestFirstForCurrentUser() throws Exception {
        LearningAnalyticsService analytics = mock(LearningAnalyticsService.class);
        LearningAiAnalysisRecordMapper records = mock(LearningAiAnalysisRecordMapper.class);
        ObjectMapper mapper = new ObjectMapper();
        LearningAiAdviceVO saved = new LearningAiAdviceVO(null, "上一次分析",
            List.of(new LearningAiAdviceVO.Priority("先处理链表边界", "链表通过率偏低", "复盘边界用例")),
            List.of(new LearningAiAdviceVO.KnowledgeFocus("链表", "样本已足够判断", "完成两道链表题")),
            List.of("完成两道题"),
            "kimi-k3", LocalDateTime.of(2026, 12, 26, 15, 0));
        LearningAiAnalysisRecord row = new LearningAiAnalysisRecord();
        row.setId(12L);
        row.setUserId(9L);
        row.setAnalyticsSnapshotJson("{}");
        row.setAnalysisJson(mapper.writeValueAsString(saved));
        row.setModelName("kimi-k3");
        row.setCreateTime(LocalDateTime.of(2026, 12, 26, 15, 0, 1));
        when(records.selectListByQuery(any(QueryWrapper.class))).thenReturn(List.of(row));
        LearningAiAnalysisService service = new LearningAiAnalysisService(analytics,
            mock(AiDiagnosisInsightService.class), mock(LearningAnalysisModelClient.class), records, mapper);

        List<LearningAiAdviceVO> history = service.history(9L);

        assertEquals(1, history.size());
        assertEquals(12L, history.get(0).id());
        assertEquals("上一次分析", history.get(0).summary());
        assertEquals("先处理链表边界", history.get(0).priorities().get(0).title());
        assertEquals(row.getCreateTime(), history.get(0).generatedAt());
    }

    @Test
    void restoresLegacyRecordsWithoutTheirStrengthsSection() throws Exception {
        LearningAnalyticsService analytics = mock(LearningAnalyticsService.class);
        LearningAiAnalysisRecordMapper records = mock(LearningAiAnalysisRecordMapper.class);
        LearningAiAnalysisRecord row = new LearningAiAnalysisRecord();
        row.setId(13L);
        row.setUserId(9L);
        row.setAnalyticsSnapshotJson("{}");
        row.setAnalysisJson("""
            {"summary":"旧版分析","strengths":["旧版优势"],"focusPoints":[],"actionPlan":["复习链表"],"practiceSuggestions":["完成两道题"]}
            """);
        row.setModelName("kimi-k3");
        row.setCreateTime(LocalDateTime.of(2026, 12, 26, 15, 0));
        when(records.selectListByQuery(any(QueryWrapper.class))).thenReturn(List.of(row));
        LearningAiAnalysisService service = new LearningAiAnalysisService(analytics,
            mock(AiDiagnosisInsightService.class), mock(LearningAnalysisModelClient.class), records, new ObjectMapper());

        List<LearningAiAdviceVO> history = service.history(9L);

        assertEquals(1, history.size());
        assertEquals("旧版分析", history.get(0).summary());
        assertTrue(history.get(0).priorities().isEmpty());
        assertEquals(List.of("复习链表"), history.get(0).actionPlan());
    }
}

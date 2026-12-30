package com.codeleap.analytics;

import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.recommendation.RecommendationQueryService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/analytics")
public class AnalyticsController {
    private final LearningAnalyticsService analyticsService;
    private final RecommendationQueryService recommendationQueryService;
    private final LearningAiAnalysisService aiAnalysisService;

    public AnalyticsController(LearningAnalyticsService analyticsService,
                               RecommendationQueryService recommendationQueryService,
                               LearningAiAnalysisService aiAnalysisService) {
        this.analyticsService = analyticsService;
        this.recommendationQueryService = recommendationQueryService;
        this.aiAnalysisService = aiAnalysisService;
    }

    @GetMapping("/overview")
    public ApiResponse<LearningAnalyticsVO> overview(Authentication auth,
                                                      @RequestParam(defaultValue = "14") int trendDays) {
        return ApiResponse.ok(analyticsService.overview((Long) auth.getPrincipal(), trendDays));
    }

    @GetMapping("/recommendations")
    public ApiResponse<List<RecommendedProblemVO>> recommendations(Authentication auth) {
        var view = recommendationQueryService.get((Long) auth.getPrincipal());
        List<RecommendedProblemVO> cached = view.recommendation() == null ? List.of()
            : view.recommendation().recommendations().stream()
                .map(item -> new RecommendedProblemVO(item.problemId(), item.problemNo(), item.title(),
                    item.difficulty(), item.difficultyLabel(), item.matchedKnowledgePoints(),
                    item.recommendationScore()))
                .toList();
        return ApiResponse.ok(cached);
    }

    @PostMapping("/ai-advice")
    public ApiResponse<LearningAiAdviceVO> aiAdvice(Authentication auth) {
        return ApiResponse.ok(aiAnalysisService.analyze((Long) auth.getPrincipal()));
    }

    @GetMapping("/ai-advice/history")
    public ApiResponse<List<LearningAiAdviceVO>> aiAdviceHistory(Authentication auth) {
        return ApiResponse.ok(aiAnalysisService.history((Long) auth.getPrincipal()));
    }

    @DeleteMapping("/ai-advice/history/{id}")
    public ApiResponse<Boolean> deleteAiAdviceHistory(Authentication auth, @PathVariable Long id) {
        return ApiResponse.ok(aiAnalysisService.delete((Long) auth.getPrincipal(), id));
    }
}

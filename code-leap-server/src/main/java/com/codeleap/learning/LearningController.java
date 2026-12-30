package com.codeleap.learning;

import java.time.LocalDateTime;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;
import com.codeleap.diagnosis.AiDiagnosisHistoryService;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/learning")
public class LearningController {

    private final LearningService learningService;
    private final AiDiagnosisHistoryService diagnosisHistoryService;

    public LearningController(LearningService learningService,
                              AiDiagnosisHistoryService diagnosisHistoryService) {
        this.learningService = learningService;
        this.diagnosisHistoryService = diagnosisHistoryService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<LearningModels.DashboardVO> dashboard(Authentication auth) {
        return ApiResponse.ok(learningService.dashboard((Long) auth.getPrincipal()));
    }

    @GetMapping("/diagnoses")
    public ApiResponse<PageResult<AiDiagnosisHistoryService.HistoryVO>> diagnoses(
        Authentication auth,
        @RequestParam(defaultValue = "1") int pageNum,
        @RequestParam(defaultValue = "10") int pageSize,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startTime,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endTime,
        @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(diagnosisHistoryService.page((Long) auth.getPrincipal(), pageNum, pageSize,
            startTime, endTime, keyword));
    }

    @GetMapping("/problems/{problemId}")
    public ApiResponse<LearningModels.ProblemLearningVO> overview(Authentication auth,
                                                                 @PathVariable Long problemId) {
        return ApiResponse.ok(learningService.overview((Long) auth.getPrincipal(), problemId));
    }

    @GetMapping("/problems/{problemId}/hints/{level}")
    public ApiResponse<LearningModels.HintVO> hint(Authentication auth, @PathVariable Long problemId,
                                                  @PathVariable int level) {
        return ApiResponse.ok(learningService.hint((Long) auth.getPrincipal(), problemId, level));
    }
}

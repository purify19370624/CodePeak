package com.codeleap.answer.controller;

import com.codeleap.answer.dto.AnswerAccessVO;
import com.codeleap.answer.dto.ProblemSolutionCreateRequest;
import com.codeleap.answer.dto.ProblemSolutionDetailVO;
import com.codeleap.answer.dto.ProblemSolutionSummaryVO;
import com.codeleap.answer.dto.ReferenceAnswerVO;
import com.codeleap.answer.dto.SolutionInteractionStatsVO;
import com.codeleap.answer.dto.SolutionLikeVO;
import com.codeleap.answer.service.AnswerService;
import com.codeleap.answer.service.ProblemSolutionService;
import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;

import jakarta.validation.Valid;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 登录用户先查解锁状态，再读取参考答案；读取接口本身也会强制校验。 */
@RestController
@RequestMapping("/answer")
public class AnswerController {

    private final AnswerService answerService;
    private final ProblemSolutionService solutionService;

    public AnswerController(AnswerService answerService, ProblemSolutionService solutionService) {
        this.answerService = answerService;
        this.solutionService = solutionService;
    }

    @GetMapping("/{problemId}/access")
    public ApiResponse<AnswerAccessVO> access(Authentication auth, @PathVariable Long problemId) {
        return ApiResponse.ok(answerService.access((Long) auth.getPrincipal(), problemId));
    }

    @GetMapping("/{problemId}")
    public ApiResponse<ReferenceAnswerVO> get(Authentication auth, @PathVariable Long problemId) {
        return ApiResponse.ok(answerService.get((Long) auth.getPrincipal(), problemId));
    }

    @GetMapping("/{problemId}/solutions")
    public ApiResponse<PageResult<ProblemSolutionSummaryVO>> solutions(
        Authentication auth,
        @PathVariable Long problemId,
        @RequestParam(defaultValue = "1") int pageNum,
        @RequestParam(defaultValue = "10") int pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String language,
        @RequestParam(required = false) String sort
    ) {
        return ApiResponse.ok(solutionService.list((Long) auth.getPrincipal(), problemId, pageNum, pageSize,
            keyword, language, sort));
    }

    @GetMapping("/solutions/{solutionId}")
    public ApiResponse<ProblemSolutionDetailVO> solution(Authentication auth, @PathVariable Long solutionId) {
        return ApiResponse.ok(solutionService.get((Long) auth.getPrincipal(), solutionId));
    }

    @PostMapping("/solutions/{solutionId}/like")
    public ApiResponse<SolutionLikeVO> toggleSolutionLike(Authentication auth, @PathVariable Long solutionId) {
        return ApiResponse.ok(solutionService.toggleLike((Long) auth.getPrincipal(), solutionId));
    }

    @GetMapping("/stats")
    public ApiResponse<SolutionInteractionStatsVO> solutionStats(Authentication auth) {
        return ApiResponse.ok(solutionService.stats((Long) auth.getPrincipal()));
    }

    @PostMapping("/{problemId}/solutions")
    public ApiResponse<ProblemSolutionDetailVO> publishSolution(
        Authentication auth,
        @PathVariable Long problemId,
        @Valid @RequestBody ProblemSolutionCreateRequest request
    ) {
        return ApiResponse.ok(solutionService.create((Long) auth.getPrincipal(), problemId, request));
    }
}

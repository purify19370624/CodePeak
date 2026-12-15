package com.codeleap.judge;

import com.codeleap.common.ApiResponse;

import jakarta.validation.Valid;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/judge")
public class JudgeController {

    private final JudgeService judgeService;

    public JudgeController(JudgeService judgeService) {
        this.judgeService = judgeService;
    }

    @PostMapping("/submit")
    public ApiResponse<Long> submit(Authentication auth, @Valid @RequestBody JudgeSubmitRequest req) {
        return ApiResponse.ok(judgeService.submit((Long) auth.getPrincipal(), req));
    }

    @GetMapping("/{id}")
    public ApiResponse<JudgeVO> get(Authentication auth, @PathVariable Long id) {
        return ApiResponse.ok(judgeService.get((Long) auth.getPrincipal(), id));
    }

    @GetMapping("/history")
    public ApiResponse<Page<JudgeSubmissionSummaryVO>> history(
            Authentication auth,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Long problemId) {
        return ApiResponse.ok(judgeService.history((Long) auth.getPrincipal(), pageNum, pageSize, problemId));
    }
}

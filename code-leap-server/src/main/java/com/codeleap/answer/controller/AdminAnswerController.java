package com.codeleap.answer.controller;

import com.codeleap.answer.dto.ReferenceAnswerSaveRequest;
import com.codeleap.answer.dto.ReferenceAnswerVO;
import com.codeleap.answer.service.AnswerService;
import com.codeleap.common.ApiResponse;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** /admin/** 由 SecurityConfig 统一限制为管理员。 */
@RestController
@RequestMapping("/admin/problems/{problemId}/answer")
public class AdminAnswerController {

    private final AnswerService answerService;

    public AdminAnswerController(AnswerService answerService) {
        this.answerService = answerService;
    }

    @GetMapping
    public ApiResponse<ReferenceAnswerVO> get(@PathVariable Long problemId) {
        return ApiResponse.ok(answerService.getForAdmin(problemId));
    }

    @PutMapping
    public ApiResponse<Void> save(@PathVariable Long problemId,
                                  @Valid @RequestBody ReferenceAnswerSaveRequest req) {
        answerService.save(problemId, req.referenceAnswer(), req.solutions());
        return ApiResponse.ok(null);
    }
}

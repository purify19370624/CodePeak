package com.codeleap.answer.controller;

import com.codeleap.answer.dto.AnswerAccessVO;
import com.codeleap.answer.dto.ReferenceAnswerVO;
import com.codeleap.answer.service.AnswerService;
import com.codeleap.common.ApiResponse;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 登录用户先查解锁状态，再读取参考答案；读取接口本身也会强制校验。 */
@RestController
@RequestMapping("/answer")
public class AnswerController {

    private final AnswerService answerService;

    public AnswerController(AnswerService answerService) {
        this.answerService = answerService;
    }

    @GetMapping("/{problemId}/access")
    public ApiResponse<AnswerAccessVO> access(Authentication auth, @PathVariable Long problemId) {
        return ApiResponse.ok(answerService.access((Long) auth.getPrincipal(), problemId));
    }

    @GetMapping("/{problemId}")
    public ApiResponse<ReferenceAnswerVO> get(Authentication auth, @PathVariable Long problemId) {
        return ApiResponse.ok(answerService.get((Long) auth.getPrincipal(), problemId));
    }
}

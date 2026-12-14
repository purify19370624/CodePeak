package com.codeleap.problem.controller;

import java.util.List;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.codeleap.common.ApiResponse;
import com.codeleap.problem.dto.ProblemDetailVO;
import com.codeleap.problem.dto.ProblemListVO;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.service.ProblemService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 题库读接口，登录后的用户都能访问；隐藏用例只在 /admin 下。 */
@RestController
@RequestMapping("/problem")
public class ProblemController {

    private final ProblemService problemService;

    public ProblemController(ProblemService problemService) {
        this.problemService = problemService;
    }

    @GetMapping("/list")
    public ApiResponse<Page<ProblemListVO>> list(@RequestParam(defaultValue = "1") int pageNum,
                                                 @RequestParam(defaultValue = "10") int pageSize,
                                                 @RequestParam(required = false) Integer difficulty,
                                                 @RequestParam(required = false) Long tagId,
                                                 @RequestParam(required = false) String type,
                                                 @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(problemService.page(pageNum, pageSize, difficulty, tagId, type, keyword));
    }

    @GetMapping("/tags")
    public ApiResponse<List<KnowledgeTag>> tags() {
        return ApiResponse.ok(problemService.tags());
    }

    @GetMapping("/{id}")
    public ApiResponse<ProblemDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(problemService.detail(id));
    }
}

package com.codeleap.problem.controller;

import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;
import com.codeleap.problem.dto.ProblemDetailVO;
import com.codeleap.problem.dto.ProblemListVO;
import com.codeleap.problem.dto.TestCaseVO;
import com.codeleap.problem.entity.KnowledgeTag;
import com.codeleap.problem.service.ProblemService;
import com.codeleap.problem.version.ProblemVersionService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 题库读接口，登录后的用户都能访问。 */
@RestController
@RequestMapping("/problem")
public class ProblemController {

    private final ProblemService problemService;
    private final ProblemVersionService versionService;

    public ProblemController(ProblemService problemService, ProblemVersionService versionService) {
        this.problemService = problemService;
        this.versionService = versionService;
    }

    @GetMapping("/list")
    public ApiResponse<PageResult<ProblemListVO>> list(@RequestParam(defaultValue = "1") int pageNum,
                                                 @RequestParam(defaultValue = "10") int pageSize,
                                                 @RequestParam(required = false) Integer difficulty,
                                                 @RequestParam(required = false) Long tagId,
                                                 @RequestParam(required = false) String type,
                                                 @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(versionService.page(pageNum, pageSize, difficulty, tagId, type, keyword));
    }

    @GetMapping("/tags")
    public ApiResponse<List<KnowledgeTag>> tags() {
        return ApiResponse.ok(problemService.tags());
    }

    @GetMapping("/{id}")
    public ApiResponse<ProblemDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(versionService.detail(id));
    }

    @GetMapping("/{id}/test-cases")
    public ApiResponse<List<TestCaseVO>> testCases(@PathVariable Long id) {
        return ApiResponse.ok(versionService.testCases(id));
    }
}

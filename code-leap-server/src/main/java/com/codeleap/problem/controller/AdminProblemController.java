package com.codeleap.problem.controller;

import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.problem.dto.ProblemSaveRequest;
import com.codeleap.problem.dto.TagSaveRequest;
import com.codeleap.problem.dto.TestCaseImportRequest;
import com.codeleap.problem.dto.TestCaseRequest;
import com.codeleap.problem.dto.TestCaseVO;
import com.codeleap.problem.service.ProblemService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 整个 /admin/** 在 SecurityConfig 里要求 ADMIN 角色。 */
@RestController
@RequestMapping("/admin")
public class AdminProblemController {

    private final ProblemService problemService;

    public AdminProblemController(ProblemService problemService) {
        this.problemService = problemService;
    }

    @PostMapping("/problems")
    public ApiResponse<Long> create(@Valid @RequestBody ProblemSaveRequest req) {
        return ApiResponse.ok(problemService.create(req));
    }

    @PutMapping("/problems/{id}")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody ProblemSaveRequest req) {
        problemService.update(id, req);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/problems/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        problemService.delete(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/problems/{id}/test-cases")
    public ApiResponse<List<TestCaseVO>> testCases(@PathVariable Long id) {
        return ApiResponse.ok(problemService.testCases(id));
    }

    @PostMapping("/problems/{id}/test-cases")
    public ApiResponse<Void> addTestCase(@PathVariable Long id, @RequestBody TestCaseRequest req) {
        problemService.addTestCase(id, req);
        return ApiResponse.ok(null);
    }

    @PostMapping("/problems/{id}/test-cases/import")
    public ApiResponse<Integer> importTestCases(@PathVariable Long id,
                                                @Valid @RequestBody TestCaseImportRequest req) {
        return ApiResponse.ok(problemService.importTestCases(id, req.text()));
    }

    @PutMapping("/problems/{id}/test-cases/{caseId}")
    public ApiResponse<Void> updateTestCase(@PathVariable Long id, @PathVariable Long caseId,
                                            @RequestBody TestCaseRequest req) {
        problemService.updateTestCase(id, caseId, req);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/problems/{id}/test-cases/{caseId}")
    public ApiResponse<Void> deleteTestCase(@PathVariable Long id, @PathVariable Long caseId) {
        problemService.deleteTestCase(id, caseId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/tags")
    public ApiResponse<Long> createTag(@Valid @RequestBody TagSaveRequest req) {
        return ApiResponse.ok(problemService.createTag(req));
    }

    @PutMapping("/tags/{id}")
    public ApiResponse<Void> updateTag(@PathVariable Long id, @Valid @RequestBody TagSaveRequest req) {
        problemService.updateTag(id, req);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/tags/{id}")
    public ApiResponse<Void> deleteTag(@PathVariable Long id) {
        problemService.deleteTag(id);
        return ApiResponse.ok(null);
    }
}

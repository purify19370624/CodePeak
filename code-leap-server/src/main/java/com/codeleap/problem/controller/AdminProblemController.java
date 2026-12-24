package com.codeleap.problem.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;
import com.codeleap.problem.dto.ProblemBatchDeleteRequest;
import com.codeleap.problem.dto.ProblemBatchDeleteResultVO;
import com.codeleap.problem.dto.ProblemBatchPublishRequest;
import com.codeleap.problem.dto.ProblemBatchPublishResultVO;
import com.codeleap.problem.dto.ProblemImportResultVO;
import com.codeleap.problem.dto.ProblemSaveRequest;
import com.codeleap.problem.dto.ProblemDetailVO;
import com.codeleap.problem.dto.ProblemListVO;
import com.codeleap.problem.dto.ProblemVersionVO;
import com.codeleap.problem.dto.TagSaveRequest;
import com.codeleap.problem.dto.TestCaseImportRequest;
import com.codeleap.problem.dto.TestCaseRequest;
import com.codeleap.problem.dto.TestCaseVO;
import com.codeleap.problem.service.ProblemBatchPublishService;
import com.codeleap.problem.service.ProblemBatchDeleteService;
import com.codeleap.problem.service.ProblemExcelImportService;
import com.codeleap.problem.service.ProblemImportTemplateService;
import com.codeleap.problem.service.ProblemService;
import com.codeleap.problem.version.ProblemVersionService;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 整个 /admin/** 在 SecurityConfig 里要求 ADMIN 角色。 */
@RestController
@RequestMapping("/admin")
public class AdminProblemController {

    private static final MediaType XLSX_MEDIA_TYPE =
        MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final ProblemService problemService;
    private final ProblemVersionService versionService;
    private final ProblemExcelImportService importService;
    private final ProblemImportTemplateService importTemplateService;
    private final ProblemBatchPublishService batchPublishService;
    private final ProblemBatchDeleteService batchDeleteService;

    public AdminProblemController(ProblemService problemService, ProblemVersionService versionService,
                                  ProblemExcelImportService importService,
                                  ProblemImportTemplateService importTemplateService,
                                  ProblemBatchPublishService batchPublishService,
                                  ProblemBatchDeleteService batchDeleteService) {
        this.problemService = problemService;
        this.versionService = versionService;
        this.importService = importService;
        this.importTemplateService = importTemplateService;
        this.batchPublishService = batchPublishService;
        this.batchDeleteService = batchDeleteService;
    }

    @GetMapping("/problems")
    public ApiResponse<PageResult<ProblemListVO>> list(
        @RequestParam(defaultValue = "1") int pageNum,
        @RequestParam(defaultValue = "10") int pageSize,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) Integer difficulty,
        @RequestParam(required = false) Long tagId,
        @RequestParam(required = false) String type) {
        return ApiResponse.ok(problemService.page(pageNum, pageSize, difficulty, tagId, type, keyword));
    }

    @GetMapping("/problems/{id}")
    public ApiResponse<ProblemDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(problemService.detail(id));
    }

    @GetMapping("/problems/{id}/versions")
    public ApiResponse<List<ProblemVersionVO>> versions(@PathVariable Long id) {
        return ApiResponse.ok(versionService.versions(id));
    }

    @PostMapping("/problems/{id}/versions")
    public ApiResponse<ProblemVersionVO> createVersion(@PathVariable Long id) {
        return ApiResponse.ok(versionService.createCandidate(id));
    }

    @PostMapping("/problems/{id}/versions/{versionId}/publish")
    public ApiResponse<ProblemVersionVO> publish(@PathVariable Long id, @PathVariable Long versionId) {
        return ApiResponse.ok(versionService.publish(id, versionId));
    }

    @PostMapping("/problems")
    public ApiResponse<Long> create(@Valid @RequestBody ProblemSaveRequest req) {
        return ApiResponse.ok(problemService.create(req));
    }

    @PostMapping("/problems/batch-publish")
    public ApiResponse<ProblemBatchPublishResultVO> batchPublish(
        @Valid @RequestBody ProblemBatchPublishRequest req) {
        return ApiResponse.ok(batchPublishService.publish(req.problemIds()));
    }

    @PostMapping("/problems/batch-delete")
    public ApiResponse<ProblemBatchDeleteResultVO> batchDelete(
        @Valid @RequestBody ProblemBatchDeleteRequest req) {
        return ApiResponse.ok(batchDeleteService.delete(req.problemIds()));
    }

    @GetMapping("/problems/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        byte[] template = importTemplateService.generateTemplate();
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename("题目批量导入模板.xlsx", StandardCharsets.UTF_8)
            .build();
        return ResponseEntity.ok()
            .contentType(XLSX_MEDIA_TYPE)
            .contentLength(template.length)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .cacheControl(CacheControl.noStore())
            .body(template);
    }

    @PostMapping(value = "/problems/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ProblemImportResultVO> importProblems(@RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(importService.importProblems(file));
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

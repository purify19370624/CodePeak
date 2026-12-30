package com.codeleap.problem.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.PageResult;
import com.codeleap.problem.dto.ProblemBatchPublishRequest;
import com.codeleap.problem.job.ProblemAsyncJobCreatedVO;
import com.codeleap.problem.job.ProblemAsyncJobService;
import com.codeleap.problem.job.ProblemAsyncJobVO;
import com.codeleap.problem.job.ProblemPublishJobItemVO;

import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/admin")
public class AdminProblemJobController {

    private final ProblemAsyncJobService jobService;

    public AdminProblemJobController(ProblemAsyncJobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping(value = "/problem-import-jobs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ProblemAsyncJobCreatedVO>> createImport(
        Authentication authentication,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @RequestPart("file") MultipartFile file) {
        var created = jobService.createImport(userId(authentication), idempotencyKey, file);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(created));
    }

    @PostMapping("/problem-publish-jobs")
    public ResponseEntity<ApiResponse<ProblemAsyncJobCreatedVO>> createPublish(
        Authentication authentication,
        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
        @Valid @RequestBody ProblemBatchPublishRequest request) {
        var created = jobService.createPublish(userId(authentication), idempotencyKey, request.problemIds());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(created));
    }

    @GetMapping("/problem-jobs/{jobId}")
    public ApiResponse<ProblemAsyncJobVO> job(Authentication authentication, @PathVariable String jobId) {
        return ApiResponse.ok(jobService.get(userId(authentication), jobId));
    }

    @GetMapping("/problem-jobs")
    public ApiResponse<List<ProblemAsyncJobVO>> jobs(Authentication authentication,
                                                     @RequestParam(defaultValue = "10") int limit,
                                                     @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ApiResponse.ok(jobService.list(userId(authentication), limit, activeOnly));
    }

    @GetMapping("/problem-jobs/{jobId}/items")
    public ApiResponse<PageResult<ProblemPublishJobItemVO>> items(
        Authentication authentication,
        @PathVariable String jobId,
        @RequestParam(required = false) String status,
        @RequestParam(defaultValue = "1") int pageNum,
        @RequestParam(defaultValue = "20") int pageSize) {
        return ApiResponse.ok(jobService.items(userId(authentication), jobId, status, pageNum, pageSize));
    }

    @PostMapping("/problem-jobs/{jobId}/cancel")
    public ApiResponse<ProblemAsyncJobVO> cancel(Authentication authentication, @PathVariable String jobId) {
        return ApiResponse.ok(jobService.cancel(userId(authentication), jobId));
    }

    @PostMapping("/problem-jobs/{jobId}/retry")
    public ApiResponse<ProblemAsyncJobVO> retry(Authentication authentication, @PathVariable String jobId) {
        return ApiResponse.ok(jobService.retry(userId(authentication), jobId));
    }

    @GetMapping("/problem-jobs/{jobId}/report")
    public ResponseEntity<byte[]> report(Authentication authentication, @PathVariable String jobId) {
        byte[] report = jobService.report(userId(authentication), jobId);
        ContentDisposition disposition = ContentDisposition.attachment()
            .filename("题目任务错误报告-" + jobId + ".txt", StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
            .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .body(report);
    }

    private static long userId(Authentication authentication) {
        return (Long) authentication.getPrincipal();
    }
}

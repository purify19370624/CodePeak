package com.codeleap.judge;

import java.util.concurrent.CompletableFuture;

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
import org.springframework.web.context.request.async.DeferredResult;

@RestController
@RequestMapping("/judge")
public class JudgeController {

    private final JudgeService judgeService;
    private final JudgeCompletionEventService completionEvents;

    public JudgeController(JudgeService judgeService, JudgeCompletionEventService completionEvents) {
        this.judgeService = judgeService;
        this.completionEvents = completionEvents;
    }

    @PostMapping("/submit")
    public ApiResponse<Long> submit(Authentication auth, @Valid @RequestBody JudgeSubmitRequest req) {
        return ApiResponse.ok(judgeService.submit((Long) auth.getPrincipal(), req));
    }

    @GetMapping("/{id}")
    public ApiResponse<JudgeVO> get(Authentication auth, @PathVariable Long id) {
        return ApiResponse.ok(judgeService.get((Long) auth.getPrincipal(), id));
    }

    @GetMapping("/{id}/wait")
    public DeferredResult<ApiResponse<JudgeVO>> waitForResult(
            Authentication auth,
            @PathVariable Long id,
            @RequestParam(defaultValue = "20") int timeoutSeconds) {
        Long userId = (Long) auth.getPrincipal();
        int waitSeconds = Math.min(Math.max(timeoutSeconds, 1), 25);
        DeferredResult<ApiResponse<JudgeVO>> deferred =
            new DeferredResult<>(waitSeconds * 1000L, ApiResponse.ok(null));
        CompletableFuture<Void> signal = completionEvents.register(userId, id);
        deferred.onTimeout(() -> signal.cancel(false));
        deferred.onCompletion(() -> {
            signal.cancel(false);
        });
        JudgeVO current;
        try {
            current = judgeService.get(userId, id);
        } catch (RuntimeException e) {
            signal.cancel(false);
            throw e;
        }
        if (JudgeResultCacheService.terminal(current.status())) {
            signal.cancel(false);
            deferred.setResult(ApiResponse.ok(current));
            return deferred;
        }
        signal.whenComplete((ignored, error) -> {
            if (signal.isCancelled() || deferred.isSetOrExpired()) {
                return;
            }
            if (error != null) {
                deferred.setErrorResult(error.getCause() == null ? error : error.getCause());
                return;
            }
            try {
                JudgeVO completed = judgeService.get(userId, id);
                deferred.setResult(JudgeResultCacheService.terminal(completed.status())
                    ? ApiResponse.ok(completed) : ApiResponse.ok(null));
            } catch (RuntimeException e) {
                deferred.setErrorResult(e);
            }
        });
        return deferred;
    }

    @GetMapping("/history")
    public ApiResponse<PageResult<JudgeSubmissionSummaryVO>> history(
            Authentication auth,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) Long problemId) {
        return ApiResponse.ok(judgeService.history((Long) auth.getPrincipal(), pageNum, pageSize, problemId));
    }
}

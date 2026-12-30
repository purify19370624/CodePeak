package com.codeleap.diagnosis;

import com.codeleap.common.ApiResponse;

import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/diagnoses")
public class AiDiagnosisController {
    private final AiDiagnosisQueryService service;
    private final AiDiagnosisTriggerService triggerService;

    public AiDiagnosisController(AiDiagnosisQueryService service, AiDiagnosisTriggerService triggerService) {
        this.service = service;
        this.triggerService = triggerService;
    }

    @GetMapping("/{submissionId}")
    public ApiResponse<AiDiagnosisVO> get(Authentication auth, @PathVariable Long submissionId) {
        return ApiResponse.ok(service.get((Long) auth.getPrincipal(), submissionId));
    }

    @PostMapping("/{submissionId}")
    public ResponseEntity<ApiResponse<AiDiagnosisVO>> trigger(Authentication auth,
                                                               @PathVariable Long submissionId) {
        AiDiagnosisTriggerService.TriggerResult result = triggerService.trigger(
            (Long) auth.getPrincipal(), submissionId);
        return ResponseEntity.status(result.accepted() ? HttpStatus.ACCEPTED : HttpStatus.OK)
            .body(ApiResponse.ok(result.diagnosis()));
    }
}

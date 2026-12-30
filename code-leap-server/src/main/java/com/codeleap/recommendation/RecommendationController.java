package com.codeleap.recommendation;

import com.codeleap.common.ApiResponse;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/recommendations")
public class RecommendationController {
    private final RecommendationQueryService queryService;

    public RecommendationController(RecommendationQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    public ApiResponse<RecommendationViewVO> recommendations(Authentication auth) {
        return ApiResponse.ok(queryService.get((Long) auth.getPrincipal()));
    }
}

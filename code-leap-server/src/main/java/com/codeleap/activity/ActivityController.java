package com.codeleap.activity;

import com.codeleap.common.ApiResponse;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/activity")
public class ActivityController {

    private final ActivityCalendarService calendarService;
    private final ProblemProgressService problemProgressService;

    public ActivityController(ActivityCalendarService calendarService,
                              ProblemProgressService problemProgressService) {
        this.calendarService = calendarService;
        this.problemProgressService = problemProgressService;
    }

    @GetMapping("/heatmap")
    public ApiResponse<ActivityHeatmapVO> heatmap(
            @RequestParam(required = false) Integer year,
            Authentication authentication) {
        return ApiResponse.ok(calendarService.heatmap((Long) authentication.getPrincipal(), year));
    }

    @GetMapping("/problem-progress")
    public ApiResponse<ProblemProgressVO> problemProgress(Authentication authentication) {
        return ApiResponse.ok(problemProgressService.get((Long) authentication.getPrincipal()));
    }
}

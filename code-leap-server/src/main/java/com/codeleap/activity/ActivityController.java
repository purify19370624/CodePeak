package com.codeleap.activity;

import com.codeleap.common.ApiResponse;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/activity")
public class ActivityController {

    private final ActivityCalendarService calendarService;

    public ActivityController(ActivityCalendarService calendarService) {
        this.calendarService = calendarService;
    }

    @GetMapping("/heatmap")
    public ApiResponse<ActivityHeatmapVO> heatmap(Authentication authentication) {
        return ApiResponse.ok(calendarService.heatmap((Long) authentication.getPrincipal()));
    }
}

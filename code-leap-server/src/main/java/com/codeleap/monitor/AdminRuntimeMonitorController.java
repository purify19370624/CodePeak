package com.codeleap.monitor;

import com.codeleap.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 运行监控读取接口；/admin/** 由 Spring Security 统一限制为 ADMIN。 */
@RestController
@RequestMapping("/admin/monitor")
public class AdminRuntimeMonitorController {

    private final RuntimeMonitorService monitorService;

    public AdminRuntimeMonitorController(RuntimeMonitorService monitorService) {
        this.monitorService = monitorService;
    }

    @GetMapping("/overview")
    public ApiResponse<RuntimeMonitorOverview> overview() {
        return ApiResponse.ok(monitorService.overview());
    }
}

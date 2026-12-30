package com.codeleap.config;

import java.util.LinkedHashMap;
import java.util.Map;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.BizException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 存活探针只表示进程可响应；就绪探针检查数据库、Redis 和判题服务。 */
@RestController
public class HealthController {

    private final ServiceHealthProbe healthProbe;

    public HealthController(ServiceHealthProbe healthProbe) {
        this.healthProbe = healthProbe;
    }

    @GetMapping({"/health", "/health/live"})
    public ApiResponse<String> health(@RequestParam(defaultValue = "false") boolean fail) {
        if (fail) {
            throw new BizException("boom");
        }
        return ApiResponse.ok("ok");
    }

    @GetMapping("/health/ready")
    public ResponseEntity<ApiResponse<Readiness>> ready() {
        ServiceHealthProbe.Snapshot snapshot = healthProbe.probe();
        Map<String, String> components = new LinkedHashMap<>();
        snapshot.checks().forEach(check -> components.put(check.key(), check.status()));
        components.put("judgeAuth", snapshot.judgeAuthConfigured() ? "CONFIGURED" : "MISSING");
        Readiness data = new Readiness(snapshot.ready(), components);
        if (snapshot.ready()) {
            return ResponseEntity.ok(ApiResponse.ok(data));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(new ApiResponse<>(HttpStatus.SERVICE_UNAVAILABLE.value(), "service not ready", data));
    }

    public record Readiness(boolean ready, Map<String, String> components) {
    }
}

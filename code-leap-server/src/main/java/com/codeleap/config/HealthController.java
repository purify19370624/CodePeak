package com.codeleap.config;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.BizException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 骨架自检端点，联调时确认后端和统一响应可用。 */
@RestController
public class HealthController {

    @GetMapping("/health")
    public ApiResponse<String> health(@RequestParam(defaultValue = "false") boolean fail) {
        if (fail) {
            throw new BizException("boom");
        }
        return ApiResponse.ok("ok");
    }
}

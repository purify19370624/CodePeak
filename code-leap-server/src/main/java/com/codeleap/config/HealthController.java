package com.codeleap.config;

import java.sql.Connection;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.sql.DataSource;

import com.codeleap.common.ApiResponse;
import com.codeleap.common.BizException;
import com.codeleap.judge.GoJudgeClient;

import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 存活探针只表示进程可响应；就绪探针检查数据库、Redis 和判题服务。 */
@RestController
public class HealthController {

    private final DataSource dataSource;
    private final StringRedisTemplate redisTemplate;
    private final GoJudgeClient goJudgeClient;

    public HealthController(DataSource dataSource, StringRedisTemplate redisTemplate,
                            GoJudgeClient goJudgeClient) {
        this.dataSource = dataSource;
        this.redisTemplate = redisTemplate;
        this.goJudgeClient = goJudgeClient;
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
        Map<String, String> components = new LinkedHashMap<>();
        components.put("database", databaseUp() ? "UP" : "DOWN");
        components.put("redis", redisUp() ? "UP" : "DOWN");
        components.put("judge", goJudgeClient.isHealthy() ? "UP" : "DOWN");
        components.put("judgeAuth", goJudgeClient.isAuthConfigured() ? "CONFIGURED" : "MISSING");
        boolean ready = java.util.List.of("database", "redis", "judge").stream()
            .allMatch(name -> "UP".equals(components.get(name)));
        Readiness data = new Readiness(ready, components);
        if (ready) {
            return ResponseEntity.ok(ApiResponse.ok(data));
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(new ApiResponse<>(HttpStatus.SERVICE_UNAVAILABLE.value(), "service not ready", data));
    }

    private boolean databaseUp() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(1);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean redisUp() {
        try (RedisConnection connection = redisTemplate.getConnectionFactory().getConnection()) {
            return "PONG".equalsIgnoreCase(connection.ping());
        } catch (Exception e) {
            return false;
        }
    }

    public record Readiness(boolean ready, Map<String, String> components) {
    }
}

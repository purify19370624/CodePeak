package com.codeleap.config;

import java.sql.Connection;
import java.util.List;
import javax.sql.DataSource;

import com.codeleap.judge.GoJudgeClient;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 基础设施探针；就绪检查和后台运行监控共用同一份结果。 */
@Component
public class ServiceHealthProbe {

    private final DataSource dataSource;
    private final StringRedisTemplate redisTemplate;
    private final GoJudgeClient goJudgeClient;

    public ServiceHealthProbe(DataSource dataSource, StringRedisTemplate redisTemplate,
                              GoJudgeClient goJudgeClient) {
        this.dataSource = dataSource;
        this.redisTemplate = redisTemplate;
        this.goJudgeClient = goJudgeClient;
    }

    public Snapshot probe() {
        Check database = timed("database", this::databaseUp, "连接有效", "无法建立数据库连接");
        Check redis = timed("redis", this::redisUp, "PING 正常", "无法连接 Redis");
        long judgeStartedAt = System.nanoTime();
        boolean judgeAvailable = goJudgeClient.isHealthy();
        long judgeLatencyMs = Math.max(0, (System.nanoTime() - judgeStartedAt) / 1_000_000);
        boolean judgeAuthConfigured = goJudgeClient.isAuthConfigured();
        String judgeDetail = judgeAvailable
            ? (judgeAuthConfigured ? "版本检查通过，鉴权已配置" : "版本检查通过，但未配置访问令牌")
            : "判题服务不可用";
        Check judge = new Check("judge", judgeAvailable ? "UP" : "DOWN", judgeLatencyMs, judgeDetail);
        boolean ready = "UP".equals(database.status()) && "UP".equals(redis.status()) && judgeAvailable;
        return new Snapshot(ready, judgeAuthConfigured, database, redis, judge);
    }

    private boolean databaseUp() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(1);
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean redisUp() {
        try (RedisConnection connection = redisTemplate.getConnectionFactory().getConnection()) {
            return "PONG".equalsIgnoreCase(connection.ping());
        } catch (Exception ignored) {
            return false;
        }
    }

    private Check timed(String key, BooleanSupplier action, String upDetail, String downDetail) {
        long startedAt = System.nanoTime();
        boolean up = action.getAsBoolean();
        long latencyMs = Math.max(0, (System.nanoTime() - startedAt) / 1_000_000);
        return new Check(key, up ? "UP" : "DOWN", latencyMs, up ? upDetail : downDetail);
    }

    @FunctionalInterface
    private interface BooleanSupplier {
        boolean getAsBoolean();
    }

    public record Check(String key, String status, long latencyMs, String detail) {
    }

    public record Snapshot(boolean ready, boolean judgeAuthConfigured, Check database, Check redis, Check judge) {

        public List<Check> checks() {
            return List.of(database, redis, judge);
        }
    }
}

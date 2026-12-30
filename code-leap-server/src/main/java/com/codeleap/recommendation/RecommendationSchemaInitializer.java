package com.codeleap.recommendation;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 生产库关闭了 Flyway；启动时幂等创建本模块私有表，避免依赖人工先执行 DDL。 */
@Component
public class RecommendationSchemaInitializer {
    private final JdbcTemplate jdbc;

    public RecommendationSchemaInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    public void initialize() {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS recommendation_refresh_task (
                user_id BIGINT NOT NULL PRIMARY KEY,
                change_version BIGINT NOT NULL DEFAULT 1,
                first_changed_at DATETIME NOT NULL,
                last_changed_at DATETIME NOT NULL,
                lease_owner VARCHAR(64),
                lease_until DATETIME,
                attempt_count INT NOT NULL DEFAULT 0,
                last_error VARCHAR(512)
            )
            """);
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS user_recommendation_snapshot (
                user_id BIGINT NOT NULL PRIMARY KEY,
                payload_json LONGTEXT NOT NULL,
                change_version BIGINT NOT NULL,
                computed_at DATETIME NOT NULL,
                updated_at DATETIME NOT NULL
            )
            """);
    }
}

package com.codeleap.recommendation;

import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RecommendationSnapshotMapper {
    @Select("""
        SELECT user_id, payload_json, change_version, computed_at, updated_at
          FROM user_recommendation_snapshot
         WHERE user_id = #{userId}
        """)
    RecommendationSnapshotRow findByUserId(@Param("userId") long userId);

    @Insert("""
        INSERT INTO user_recommendation_snapshot
            (user_id, payload_json, change_version, computed_at, updated_at)
        VALUES (#{userId}, #{payloadJson}, #{changeVersion}, #{computedAt}, #{updatedAt})
        ON DUPLICATE KEY UPDATE
            payload_json = VALUES(payload_json),
            change_version = VALUES(change_version),
            computed_at = VALUES(computed_at),
            updated_at = VALUES(updated_at)
        """)
    int upsert(@Param("userId") long userId, @Param("payloadJson") String payloadJson,
               @Param("changeVersion") long changeVersion, @Param("computedAt") LocalDateTime computedAt,
               @Param("updatedAt") LocalDateTime updatedAt);
}

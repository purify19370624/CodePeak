package com.codeleap.recommendation;

import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface RecommendationStateMapper {
    /** 同一个用户无论发生多少次变化都只占一行，版本号用于识别处理期间的新变化。 */
    @Insert("""
        INSERT INTO recommendation_refresh_task
            (user_id, change_version, first_changed_at, last_changed_at, attempt_count)
        VALUES (#{userId}, 1, #{now}, #{now}, 0)
        ON DUPLICATE KEY UPDATE
            change_version = change_version + 1,
            last_changed_at = VALUES(last_changed_at),
            attempt_count = 0,
            last_error = NULL
        """)
    int markChanged(@Param("userId") long userId, @Param("now") LocalDateTime now);

    /** 首次打开且尚无任何快照时只登记一次，重复读取不会不断增加版本号。 */
    @Insert("""
        INSERT INTO recommendation_refresh_task
            (user_id, change_version, first_changed_at, last_changed_at, attempt_count)
        VALUES (#{userId}, 1, #{now}, #{now}, 0)
        ON DUPLICATE KEY UPDATE user_id = user_id
        """)
    int ensurePending(@Param("userId") long userId, @Param("now") LocalDateTime now);

    @Select("""
        SELECT user_id, change_version, first_changed_at, last_changed_at,
               lease_owner, lease_until, attempt_count, last_error
          FROM recommendation_refresh_task
         WHERE lease_until IS NULL OR lease_until < #{now}
         ORDER BY first_changed_at, user_id
         LIMIT 1
        """)
    RecommendationRefreshTaskRow selectClaimCandidate(@Param("now") LocalDateTime now);

    @Update("""
        UPDATE recommendation_refresh_task
           SET lease_owner = #{owner}, lease_until = #{leaseUntil}
         WHERE user_id = #{userId}
           AND change_version = #{changeVersion}
           AND (lease_until IS NULL OR lease_until < #{now})
        """)
    int claim(@Param("userId") long userId, @Param("changeVersion") long changeVersion,
              @Param("owner") String owner, @Param("leaseUntil") LocalDateTime leaseUntil,
              @Param("now") LocalDateTime now);

    @Delete("""
        DELETE FROM recommendation_refresh_task
         WHERE user_id = #{userId} AND change_version = #{changeVersion} AND lease_owner = #{owner}
        """)
    int acknowledge(@Param("userId") long userId, @Param("changeVersion") long changeVersion,
                    @Param("owner") String owner);

    @Update("""
        UPDATE recommendation_refresh_task
           SET lease_owner = NULL, lease_until = NULL
         WHERE user_id = #{userId} AND lease_owner = #{owner}
        """)
    int releaseLease(@Param("userId") long userId, @Param("owner") String owner);

    @Update("""
        UPDATE recommendation_refresh_task
           SET lease_owner = NULL, lease_until = NULL,
               attempt_count = attempt_count + 1, last_error = #{error}
         WHERE user_id = #{userId} AND change_version = #{changeVersion} AND lease_owner = #{owner}
        """)
    int recordFailure(@Param("userId") long userId, @Param("changeVersion") long changeVersion,
                      @Param("owner") String owner, @Param("error") String error);
}

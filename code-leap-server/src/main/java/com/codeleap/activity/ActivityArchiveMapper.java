package com.codeleap.activity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ActivityArchiveMapper {

    @Insert("""
        INSERT IGNORE INTO user_activity_event
            (event_id, user_id, activity_date, delta, occurred_at, create_time)
        SELECT #{eventId}, #{userId}, #{activityDate}, #{delta}, #{occurredAt}, CURRENT_TIMESTAMP
          FROM sys_user
         WHERE id = #{userId}
           AND deleted = 0
        """)
    int insertEventIfAbsent(@Param("eventId") String eventId,
                            @Param("userId") long userId,
                            @Param("activityDate") LocalDate activityDate,
                            @Param("delta") int delta,
                            @Param("occurredAt") Instant occurredAt);

    @Insert("""
        INSERT INTO user_activity_daily (user_id, activity_date, activity_count, create_time, update_time)
        VALUES (#{userId}, #{activityDate}, #{delta}, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        ON DUPLICATE KEY UPDATE
            activity_count = activity_count + #{delta},
            update_time = CURRENT_TIMESTAMP
        """)
    int incrementDaily(@Param("userId") long userId,
                       @Param("activityDate") LocalDate activityDate,
                       @Param("delta") int delta);

    @Select("""
        SELECT activity_date, activity_count
          FROM user_activity_daily
         WHERE user_id = #{userId}
           AND activity_date BETWEEN #{startDate} AND #{endDate}
         ORDER BY activity_date
        """)
    List<ActivityDailyRow> selectDailyRange(@Param("userId") long userId,
                                            @Param("startDate") LocalDate startDate,
                                            @Param("endDate") LocalDate endDate);

    @Select("SELECT YEAR(create_time) FROM sys_user WHERE id = #{userId} AND deleted = 0")
    Integer selectUserRegistrationYear(@Param("userId") long userId);

    /**
     * Compatibility path for deployments where the archive DDL has not been applied yet.
     * The long-term source remains user_activity_daily; this keeps the profile usable during rollout.
     */
    @Select("""
        SELECT DATE(create_time) AS activity_date, COUNT(*) AS activity_count
          FROM judge_submission
         WHERE user_id = #{userId}
           AND create_time >= #{startDate}
           AND create_time < #{endDateExclusive}
         GROUP BY DATE(create_time)
         ORDER BY activity_date
        """)
    List<ActivityDailyRow> selectSubmissionDailyRange(@Param("userId") long userId,
                                                      @Param("startDate") LocalDate startDate,
                                                      @Param("endDateExclusive") LocalDate endDateExclusive);

}

package com.codeleap.problem.mapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.problem.dto.DailyProblemRow;
import com.codeleap.problem.dto.DailyProblemStatRow;
import com.codeleap.problem.dto.DailyProblemTagRow;
import com.codeleap.problem.dto.DailyRecommendationConfigRow;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DailyRecommendationMapper {

    @Select("""
        SELECT COUNT(*)
          FROM judge_submission
         WHERE create_time >= #{startTime}
           AND create_time < #{endTime}
        """)
    long countSubmissions(@Param("startTime") LocalDateTime startTime,
                          @Param("endTime") LocalDateTime endTime);

    @Select("""
        SELECT problem_id, COUNT(*) AS submission_count, COUNT(DISTINCT user_id) AS user_count
          FROM judge_submission
         WHERE create_time >= #{startTime}
           AND create_time < #{endTime}
         GROUP BY problem_id
         ORDER BY problem_id
        """)
    List<DailyProblemStatRow> selectProblemStats(@Param("startTime") LocalDateTime startTime,
                                                @Param("endTime") LocalDateTime endTime);

    @Insert("""
        INSERT INTO daily_stats
            (stat_date, problem_id, submission_count, user_count, create_time, update_time)
        VALUES
            (#{statDate}, #{problemId}, #{submissionCount}, #{userCount}, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        ON DUPLICATE KEY UPDATE
            submission_count = VALUES(submission_count),
            user_count = VALUES(user_count),
            update_time = CURRENT_TIMESTAMP
        """)
    int upsertDailyStat(@Param("statDate") LocalDate statDate,
                        @Param("problemId") long problemId,
                        @Param("submissionCount") long submissionCount,
                        @Param("userCount") long userCount);

    @Select("""
        SELECT problem_id
          FROM daily_stats
         WHERE stat_date = #{statDate}
         ORDER BY submission_count DESC, user_count DESC, problem_id ASC
         LIMIT #{limit}
        """)
    List<Long> selectTopProblemIds(@Param("statDate") LocalDate statDate,
                                   @Param("limit") int limit);

    @Select("""
        SELECT config_date, limit_n, yesterday_submissions, algorithm_mode,
               previous_limit_n, source_date, candidate_count
          FROM daily_recommend_config
         WHERE config_date = #{configDate}
        """)
    DailyRecommendationConfigRow selectConfigByDate(@Param("configDate") LocalDate configDate);

    @Select("""
        SELECT config_date, limit_n, yesterday_submissions, algorithm_mode,
               previous_limit_n, source_date, candidate_count
          FROM daily_recommend_config
         WHERE config_date < #{configDate}
         ORDER BY config_date DESC
         LIMIT 1
        """)
    DailyRecommendationConfigRow selectPreviousConfig(@Param("configDate") LocalDate configDate);

    @Insert("""
        INSERT INTO daily_recommend_config
            (config_date, limit_n, yesterday_submissions, algorithm_mode,
             previous_limit_n, source_date, candidate_count, create_time, update_time)
        VALUES
            (#{configDate}, #{limitN}, #{yesterdaySubmissions}, #{algorithmMode},
             #{previousLimitN}, #{sourceDate}, #{candidateCount}, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        ON DUPLICATE KEY UPDATE
            limit_n = VALUES(limit_n),
            yesterday_submissions = VALUES(yesterday_submissions),
            algorithm_mode = VALUES(algorithm_mode),
            previous_limit_n = VALUES(previous_limit_n),
            source_date = VALUES(source_date),
            candidate_count = VALUES(candidate_count),
            update_time = CURRENT_TIMESTAMP
        """)
    int upsertConfig(@Param("configDate") LocalDate configDate,
                     @Param("limitN") int limitN,
                     @Param("yesterdaySubmissions") long yesterdaySubmissions,
                     @Param("algorithmMode") String algorithmMode,
                     @Param("previousLimitN") Integer previousLimitN,
                     @Param("sourceDate") LocalDate sourceDate,
                     @Param("candidateCount") int candidateCount);

    @Select("""
        SELECT p.id,
               p.problem_no,
               pv.title,
               pv.difficulty,
               pv.problem_type AS type
          FROM problem p
          JOIN problem_version pv
            ON pv.id = p.published_version_id
           AND pv.status = 'PUBLISHED'
         WHERE p.deleted = 0
         ORDER BY p.id
        """)
    List<DailyProblemRow> selectPublishedProblems();

    @Select("""
        SELECT pv.problem_id, pvt.tag_name
          FROM problem p
          JOIN problem_version pv
            ON pv.id = p.published_version_id
           AND pv.status = 'PUBLISHED'
          JOIN problem_version_tag pvt
            ON pvt.version_id = pv.id
         WHERE p.deleted = 0
         ORDER BY pv.problem_id, pvt.id
        """)
    List<DailyProblemTagRow> selectPublishedProblemTags();
}

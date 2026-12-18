package com.codeleap.learning;

import java.util.List;

import com.codeleap.problem.version.ProblemVersion;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface LearningStatsMapper {

    @Select("""
        SELECT COUNT(*) AS total_studied,
               COALESCE(SUM(CASE WHEN accepted = 1 AND assisted = 0 THEN 1 ELSE 0 END), 0) AS mastered,
               COALESCE(SUM(CASE WHEN accepted = 1 AND assisted = 1 THEN 1 ELSE 0 END), 0) AS needs_review,
               COALESCE(SUM(CASE WHEN accepted = 0 THEN 1 ELSE 0 END), 0) AS learning
          FROM (
                SELECT s.problem_id,
                       s.problem_version_id,
                       MAX(CASE WHEN s.status = 'AC' THEN 1 ELSE 0 END) AS accepted,
                       MAX(CASE WHEN e.id IS NULL THEN 0 ELSE 1 END) AS assisted
                  FROM judge_submission s
                  LEFT JOIN learning_event e
                    ON e.user_id = s.user_id
                   AND e.problem_id = s.problem_id
                   AND COALESCE(e.problem_version_id, -1) = COALESCE(s.problem_version_id, -1)
                   AND e.event_type IN ('HINT_VIEWED', 'ANSWER_VIEWED')
                 WHERE s.user_id = #{userId}
                   AND s.status IN ('AC', 'CE', 'WA', 'TLE', 'MLE', 'OLE', 'RE')
                   AND COALESCE(s.problem_version_id, -1) = (
                        SELECT COALESCE(latest.problem_version_id, -1)
                          FROM judge_submission latest
                         WHERE latest.user_id = s.user_id
                           AND latest.problem_id = s.problem_id
                           AND latest.status IN ('AC', 'CE', 'WA', 'TLE', 'MLE', 'OLE', 'RE')
                         ORDER BY latest.id DESC
                         LIMIT 1
                   )
                 GROUP BY s.problem_id, s.problem_version_id
               ) per_problem
        """)
    LearningDashboardStats dashboard(@Param("userId") Long userId);

    @Select("""
        SELECT pv.id, pv.problem_id, pv.title, pv.difficulty
          FROM problem_version pv
         WHERE pv.status = 'PUBLISHED'
           AND NOT EXISTS (
                SELECT 1
                  FROM judge_submission s
                 WHERE s.user_id = #{userId}
                   AND s.status = 'AC'
                   AND s.problem_version_id = pv.id
           )
         ORDER BY pv.published_at DESC, pv.id DESC
         LIMIT #{limit}
        """)
    List<ProblemVersion> recommendations(@Param("userId") Long userId, @Param("limit") int limit);
}

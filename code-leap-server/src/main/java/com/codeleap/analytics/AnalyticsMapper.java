package com.codeleap.analytics;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AnalyticsMapper {
    @Select("""
        SELECT id, problem_id, status, create_time
          FROM judge_submission
         WHERE user_id = #{userId}
           AND status IN ('AC', 'WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE', 'SE')
         ORDER BY create_time, id
        """)
    List<SubmissionFactRow> selectTerminalSubmissions(@Param("userId") long userId);

    @Select("""
        SELECT tag.id AS tag_id, tag.name AS tag_name, tag.description,
               COUNT(DISTINCT submission.problem_id) AS practiced_problems,
               COUNT(DISTINCT CASE WHEN submission.status = 'AC' THEN submission.problem_id END) AS passed_problems,
               COUNT(DISTINCT CASE
                   WHEN submission.status = 'AC' AND submission.id = (
                       SELECT MIN(first_submission.id)
                         FROM judge_submission first_submission
                        WHERE first_submission.user_id = submission.user_id
                          AND first_submission.problem_id = submission.problem_id
                          AND first_submission.status IN ('AC', 'WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE', 'SE')
                   ) THEN submission.problem_id
               END) AS first_submission_passed
          FROM judge_submission submission
          JOIN problem_tag relation ON relation.problem_id = submission.problem_id
          JOIN knowledge_tag tag ON tag.id = relation.tag_id
         WHERE submission.user_id = #{userId}
           AND submission.status IN ('AC', 'WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE', 'SE')
         GROUP BY tag.id, tag.name, tag.description, tag.create_time
         ORDER BY tag.id
        """)
    List<KnowledgeMasteryRow> selectKnowledgeMastery(@Param("userId") long userId);

    @Select("""
        <script>
        SELECT problem.id AS problem_id, problem.problem_no, problem.title, problem.difficulty,
               tag.id AS tag_id, tag.name AS tag_name
          FROM problem
          JOIN problem_tag relation ON relation.problem_id = problem.id
          JOIN knowledge_tag tag ON tag.id = relation.tag_id
         WHERE problem.deleted = 0
           AND problem.published_version_id IS NOT NULL
           AND problem.problem_type = 'PROGRAMMING'
           AND tag.id IN
           <foreach collection='tagIds' item='tagId' open='(' separator=',' close=')'>
               #{tagId}
           </foreach>
           AND NOT EXISTS (
               SELECT 1 FROM judge_submission passed
                WHERE passed.user_id = #{userId}
                  AND passed.problem_id = problem.id
                  AND passed.status = 'AC'
           )
         ORDER BY problem.difficulty, problem.id
         LIMIT 300
        </script>
        """)
    List<RecommendationCandidateRow> selectRecommendationCandidates(@Param("userId") long userId,
                                                                       @Param("tagIds") List<Long> tagIds);
}

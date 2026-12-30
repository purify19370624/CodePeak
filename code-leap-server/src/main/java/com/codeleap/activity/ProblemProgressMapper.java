package com.codeleap.activity;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProblemProgressMapper {

    @Select("""
        SELECT COUNT(*)
          FROM problem
         WHERE deleted = 0
           AND published_version_id IS NOT NULL
        """)
    long countTotalProblems();

    @Select("""
        SELECT COUNT(*)
          FROM problem
         WHERE deleted = 0
           AND published_version_id IS NOT NULL
           AND difficulty = #{difficulty}
        """)
    long countTotalProblemsByDifficulty(@Param("difficulty") int difficulty);

    @Select("""
        SELECT COUNT(DISTINCT submission.problem_id)
          FROM judge_submission submission
          JOIN problem p ON p.id = submission.problem_id
         WHERE submission.user_id = #{userId}
           AND submission.status = 'AC'
           AND p.deleted = 0
           AND p.published_version_id IS NOT NULL
        """)
    long countSolvedProblems(@Param("userId") long userId);

    @Select("""
        SELECT COUNT(DISTINCT submission.problem_id)
          FROM judge_submission submission
          JOIN problem p ON p.id = submission.problem_id
         WHERE submission.user_id = #{userId}
           AND submission.status = 'AC'
           AND p.deleted = 0
           AND p.published_version_id IS NOT NULL
           AND p.difficulty = #{difficulty}
        """)
    long countSolvedProblemsByDifficulty(@Param("userId") long userId,
                                         @Param("difficulty") int difficulty);

    @Select("""
        SELECT COUNT(*)
          FROM judge_submission
         WHERE user_id = #{userId}
        """)
    long countSubmissions(@Param("userId") long userId);

    @Select("""
        SELECT COUNT(*)
          FROM judge_submission
         WHERE user_id = #{userId}
           AND status = 'AC'
        """)
    long countAcceptedSubmissions(@Param("userId") long userId);

    @Select("""
        SELECT submission.language, COUNT(DISTINCT submission.problem_id) AS solved_count
          FROM judge_submission submission
          JOIN problem p ON p.id = submission.problem_id
         WHERE submission.user_id = #{userId}
           AND submission.status = 'AC'
           AND p.deleted = 0
           AND p.published_version_id IS NOT NULL
         GROUP BY submission.language
        """)
    List<LanguageProgressRow> selectLanguageProgress(@Param("userId") long userId);

    @Select("""
        SELECT tag.name, COUNT(DISTINCT submission.problem_id) AS solved_count
          FROM judge_submission submission
          JOIN problem p ON p.id = submission.problem_id
          JOIN problem_tag relation ON relation.problem_id = p.id
          JOIN knowledge_tag tag ON tag.id = relation.tag_id
         WHERE submission.user_id = #{userId}
           AND submission.status = 'AC'
           AND p.deleted = 0
           AND p.published_version_id IS NOT NULL
         GROUP BY tag.id, tag.name
         ORDER BY solved_count DESC, tag.name
         LIMIT 50
        """)
    List<SkillProgressRow> selectSkillProgress(@Param("userId") long userId);

    @Select("""
        SELECT COUNT(DISTINCT submission.problem_id)
          FROM judge_submission submission
          JOIN problem p ON p.id = submission.problem_id
          JOIN problem_version version
            ON version.id = COALESCE(submission.problem_version_id, p.published_version_id)
         WHERE submission.user_id = #{userId}
           AND submission.status = 'AC'
           AND p.deleted = 0
           AND p.published_version_id IS NOT NULL
           AND version.skill_category = #{category}
        """)
    long countSolvedBySkillCategory(@Param("userId") long userId,
                                    @Param("category") String category);
}

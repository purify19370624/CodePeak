package com.codeleap.recommendation;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RecommendationMapper {

    /** 用户只要某题得到过 AC 就视为已通过，因此通过率是“通过题数 / 练习过题数”。 */
    @Select("""
        SELECT tag.id AS tag_id,
               tag.name AS tag_name,
               COUNT(DISTINCT submission.problem_id) AS practiced_problems,
               COUNT(DISTINCT CASE WHEN submission.status = 'AC' THEN submission.problem_id END) AS passed_problems
          FROM judge_submission submission
          JOIN problem_tag relation ON relation.problem_id = submission.problem_id
          JOIN knowledge_tag tag ON tag.id = relation.tag_id
         WHERE submission.user_id = #{userId}
           AND submission.status IN ('AC', 'WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE', 'SE')
         GROUP BY tag.id, tag.name
         ORDER BY tag.id
        """)
    List<KnowledgeMasteryRow> selectKnowledgeMastery(@Param("userId") long userId);

    @Select("""
        SELECT submission.id,
               submission.problem_id,
               problem.difficulty,
               submission.status,
               submission.create_time
          FROM judge_submission submission
          JOIN problem problem ON problem.id = submission.problem_id
         WHERE submission.user_id = #{userId}
           AND submission.status IN ('AC', 'WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE', 'SE')
           AND submission.create_time >= #{since}
           AND submission.create_time <= #{until}
         ORDER BY submission.create_time DESC, submission.id DESC
         LIMIT 100
        """)
    List<RecentSubmissionRow> selectRecentSubmissions(@Param("userId") long userId,
                                                       @Param("since") LocalDateTime since,
                                                       @Param("until") LocalDateTime until);

    /**
     * 只有证据充分的 AI 结论参与推荐；有限证据不会改变学情权重。
     *
     * ai_diagnosis_knowledge_tag 保存的是标签名称快照，而生产库中该表与 knowledge_tag
     * 可能使用不同的 utf8mb4 排序规则，直接按名称 JOIN 会触发 MySQL error 1267。
     * 这里只按数值 result_id 连接，标签名称关联与归一化统一放到 Java 中完成。
     */
    @Select("""
        SELECT result.id AS result_id,
               result.primary_category,
               result.create_time,
               diagnosis_tag.tag_name
          FROM ai_diagnosis_result result
          JOIN ai_diagnosis_knowledge_tag diagnosis_tag ON diagnosis_tag.result_id = result.id
         WHERE result.user_id = #{userId}
           AND result.evidence_sufficiency = 'SUFFICIENT'
           AND result.create_time >= #{since}
           AND result.create_time <= #{until}
         ORDER BY result.create_time DESC, result.id DESC, diagnosis_tag.tag_name
        """)
    List<RecentAiErrorRow> selectRecentAiErrors(@Param("userId") long userId,
                                                @Param("since") LocalDateTime since,
                                                @Param("until") LocalDateTime until);

    /**
     * 候选集在 SQL 中完成四个硬约束：关联重点知识点、已发布、未删除、用户尚未通过。
     * 只取编程题；打分和 Top 5 留在 Java 中完成，便于单测和后续增加可配置权重。
     */
    @Select("""
        <script>
        SELECT problem.id AS problem_id,
               problem.problem_no,
               problem.title,
               problem.difficulty,
               relation.tag_id,
               tag.name AS tag_name
          FROM problem problem
          JOIN problem_tag relation ON relation.problem_id = problem.id
          JOIN knowledge_tag tag ON tag.id = relation.tag_id
         WHERE problem.deleted = 0
           AND problem.published_version_id IS NOT NULL
           AND problem.problem_type = 'PROGRAMMING'
           AND relation.tag_id IN
           <foreach collection='tagIds' item='tagId' open='(' separator=',' close=')'>
               #{tagId}
           </foreach>
           AND NOT EXISTS (
               SELECT 1
                 FROM judge_submission passed
                WHERE passed.user_id = #{userId}
                  AND passed.problem_id = problem.id
                  AND passed.status = 'AC'
           )
         ORDER BY problem.id, relation.tag_id
         LIMIT 600
        </script>
        """)
    List<RecommendationCandidateRow> selectCandidates(@Param("userId") long userId,
                                                       @Param("tagIds") List<Long> tagIds);

    /** 冷启动没有学情可匹配时，从已发布、有标签且未通过的编程题中取一小批。 */
    @Select("""
        SELECT problem.id AS problem_id,
               problem.problem_no,
               problem.title,
               problem.difficulty,
               relation.tag_id,
               tag.name AS tag_name
          FROM problem problem
          JOIN problem_tag relation ON relation.problem_id = problem.id
          JOIN knowledge_tag tag ON tag.id = relation.tag_id
         WHERE problem.deleted = 0
           AND problem.published_version_id IS NOT NULL
           AND problem.problem_type = 'PROGRAMMING'
           AND NOT EXISTS (
               SELECT 1
                 FROM judge_submission passed
                WHERE passed.user_id = #{userId}
                  AND passed.problem_id = problem.id
                  AND passed.status = 'AC'
           )
         ORDER BY problem.difficulty, problem.id, relation.tag_id
         LIMIT 120
        """)
    List<RecommendationCandidateRow> selectStarterCandidates(@Param("userId") long userId);
}

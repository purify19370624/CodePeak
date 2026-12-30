package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AiDiagnosisResultMapper {
    @Select("""
        SELECT id, task_id, submission_id, user_id, primary_category, evidence_sufficiency,
               result_json, prompt_version, model_name, schema_version, create_time
          FROM ai_diagnosis_result
         WHERE submission_id = #{submissionId} AND user_id = #{userId}
        """)
    AiDiagnosisResultRecord findBySubmissionAndUser(@Param("submissionId") Long submissionId,
                                                     @Param("userId") Long userId);

    @Insert("""
        INSERT INTO ai_diagnosis_result
            (task_id, submission_id, user_id, problem_version_id, primary_category,
             evidence_sufficiency, result_json, prompt_version, model_name, schema_version, create_time)
        SELECT #{taskId}, #{submissionId}, #{userId}, js.problem_version_id, #{primaryCategory},
               #{evidenceSufficiency}, #{resultJson}, #{promptVersion}, #{modelName}, #{schemaVersion}, #{createTime}
          FROM judge_submission js WHERE js.id = #{submissionId}
        """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AiDiagnosisResultRecord record);

    @Insert("""
        INSERT INTO ai_diagnosis_knowledge_tag (result_id, tag_name, create_time)
        VALUES (#{resultId}, #{tagName}, #{now})
        """)
    int insertTag(@Param("resultId") Long resultId, @Param("tagName") String tagName,
                  @Param("now") LocalDateTime now);

    @Select("""
        SELECT primary_category AS label, COUNT(*) AS total
          FROM ai_diagnosis_result
         WHERE user_id = #{userId} AND evidence_sufficiency = 'SUFFICIENT'
           AND create_time >= #{start} AND create_time < #{end}
         GROUP BY primary_category ORDER BY total DESC, label
        """)
    List<AiDiagnosisCountRow> countByCategory(@Param("userId") Long userId,
                                               @Param("start") LocalDateTime start,
                                               @Param("end") LocalDateTime end);

    @Select("""
        SELECT k.tag_name AS label, COUNT(*) AS total
          FROM ai_diagnosis_result r
          JOIN ai_diagnosis_knowledge_tag k ON k.result_id = r.id
         WHERE r.user_id = #{userId} AND r.evidence_sufficiency = 'SUFFICIENT'
           AND r.create_time >= #{start} AND r.create_time < #{end}
         GROUP BY k.tag_name ORDER BY total DESC, label
        """)
    List<AiDiagnosisCountRow> countByKnowledgeTag(@Param("userId") Long userId,
                                                   @Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end);

    @Delete("DELETE FROM ai_diagnosis_knowledge_tag WHERE result_id IN (SELECT id FROM ai_diagnosis_result WHERE task_id = #{taskId})")
    int deleteTagsByTaskId(@Param("taskId") Long taskId);

    @Delete("DELETE FROM ai_diagnosis_result WHERE task_id = #{taskId}")
    int deleteByTaskId(@Param("taskId") Long taskId);
}

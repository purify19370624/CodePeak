package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;

import com.mybatisflex.core.BaseMapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AiDiagnosisTaskMapper extends BaseMapper<AiDiagnosisTask> {

    @Insert("""
        INSERT INTO ai_diagnosis_task
            (submission_id, user_id, status, attempt_count, max_attempts, create_time, update_time)
        VALUES (#{submissionId}, #{userId}, 'QUEUED', 0, #{maxAttempts}, #{now}, #{now})
        ON DUPLICATE KEY UPDATE submission_id = submission_id
        """)
    int insertIfAbsent(@Param("submissionId") Long submissionId, @Param("userId") Long userId,
                       @Param("maxAttempts") int maxAttempts, @Param("now") LocalDateTime now);

    @Select("""
        SELECT * FROM ai_diagnosis_task
         WHERE (status = 'QUEUED' AND (next_retry_at IS NULL OR next_retry_at <= #{now}))
            OR (status = 'RETRY_WAIT' AND next_retry_at IS NOT NULL AND next_retry_at <= #{now})
         ORDER BY create_time, id LIMIT #{limit}
        """)
    List<AiDiagnosisTask> findDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Select("SELECT * FROM ai_diagnosis_task WHERE submission_id = #{submissionId}")
    AiDiagnosisTask findBySubmissionId(@Param("submissionId") Long submissionId);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = 'PROCESSING', attempt_count = attempt_count + 1,
               lease_owner = #{owner}, lease_until = #{leaseUntil}, next_retry_at = NULL,
               started_at = COALESCE(started_at, #{now}), update_time = #{now}
         WHERE id = #{id} AND attempt_count < max_attempts
           AND ((status = 'QUEUED' AND (next_retry_at IS NULL OR next_retry_at <= #{now}))
             OR (status = 'RETRY_WAIT' AND next_retry_at IS NOT NULL AND next_retry_at <= #{now})
             OR (status = 'PROCESSING' AND lease_until < #{now}))
        """)
    int claim(@Param("id") Long id, @Param("owner") String owner,
              @Param("leaseUntil") LocalDateTime leaseUntil, @Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = 'COMPLETED', result_json = #{result}, error_code = NULL, error_message = NULL,
               lease_owner = NULL, lease_until = NULL, next_retry_at = NULL,
               completed_at = #{now}, update_time = #{now}
         WHERE id = #{id} AND status = 'PROCESSING' AND lease_owner = #{owner}
           AND attempt_count = #{attempt}
        """)
    int complete(@Param("id") Long id, @Param("owner") String owner, @Param("attempt") int attempt,
                 @Param("result") String result, @Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = CASE WHEN #{nextRetryAt} IS NULL THEN 'FAILED' ELSE 'RETRY_WAIT' END,
               error_code = #{errorCode}, error_message = #{message},
               next_retry_at = #{nextRetryAt}, lease_owner = NULL, lease_until = NULL,
               update_time = #{now}
         WHERE id = #{id} AND status = 'PROCESSING' AND lease_owner = #{owner}
           AND attempt_count = #{attempt}
        """)
    int fail(@Param("id") Long id, @Param("owner") String owner, @Param("attempt") int attempt,
             @Param("errorCode") String errorCode, @Param("message") String message,
             @Param("nextRetryAt") LocalDateTime nextRetryAt, @Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET context_snapshot = #{context}, prompt_version = #{promptVersion}, model_name = #{model},
               schema_version = #{schemaVersion},
               update_time = #{now}
         WHERE id = #{id} AND context_snapshot IS NULL
        """)
    int saveContext(@Param("id") Long id, @Param("context") String context,
                    @Param("promptVersion") String promptVersion, @Param("model") String model,
                    @Param("schemaVersion") String schemaVersion,
                    @Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = 'QUEUED', lease_owner = NULL, lease_until = NULL,
               next_retry_at = #{now}, error_code = 'LEASE_EXPIRED',
               error_message = '诊断处理超时，等待重新处理', update_time = #{now}
         WHERE status = 'PROCESSING' AND lease_until < #{now} AND attempt_count < max_attempts
        """)
    int recoverExpired(@Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = 'FAILED', lease_owner = NULL, lease_until = NULL, next_retry_at = NULL,
               error_code = 'LEASE_EXPIRED', error_message = '诊断处理超时，请稍后重新提交代码',
               update_time = #{now}
         WHERE status = 'PROCESSING' AND lease_until < #{now} AND attempt_count >= max_attempts
        """)
    int failExpiredAtLimit(@Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = 'QUEUED', attempt_count = 0, next_retry_at = NULL,
               lease_owner = NULL, lease_until = NULL, error_code = NULL, error_message = NULL,
               result_json = NULL, completed_at = NULL, update_time = #{now}
         WHERE id = #{id} AND status = 'FAILED'
        """)
    int resetFailed(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_task
           SET status = 'QUEUED', attempt_count = 0, next_retry_at = NULL,
               lease_owner = NULL, lease_until = NULL, error_code = NULL, error_message = NULL,
               result_json = NULL, completed_at = NULL, started_at = NULL,
               prompt_version = #{promptVersion}, schema_version = #{schemaVersion},
               model_name = #{modelName}, update_time = #{now}
         WHERE id = #{id} AND status = 'COMPLETED'
           AND (prompt_version IS NULL OR prompt_version <> #{promptVersion})
        """)
    int resetCompletedForPrompt(@Param("id") Long id, @Param("promptVersion") String promptVersion,
                                @Param("schemaVersion") String schemaVersion,
                                @Param("modelName") String modelName, @Param("now") LocalDateTime now);
}

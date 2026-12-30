package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface AiDiagnosisOutboxMapper {
    @Insert("""
        INSERT INTO ai_diagnosis_outbox
            (event_id, task_id, status, attempt_count, next_attempt_at, create_time, update_time)
        VALUES (#{eventId}, #{taskId}, 'PENDING', 0, #{now}, #{now}, #{now})
        """)
    int insert(@Param("eventId") String eventId, @Param("taskId") Long taskId,
               @Param("now") LocalDateTime now);

    default int insert(Long taskId, LocalDateTime now) {
        return insert(UUID.randomUUID().toString(), taskId, now);
    }

    @Select("""
        SELECT * FROM ai_diagnosis_outbox
         WHERE status = 'PENDING' AND next_attempt_at <= #{now}
         ORDER BY next_attempt_at, id LIMIT #{limit}
        """)
    List<AiDiagnosisOutbox> findDue(@Param("now") LocalDateTime now, @Param("limit") int limit);

    @Update("""
        UPDATE ai_diagnosis_outbox
           SET status = 'SENT', sent_at = #{now}, update_time = #{now}, last_error = NULL
         WHERE id = #{id} AND status = 'PENDING'
        """)
    int markSent(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("""
        UPDATE ai_diagnosis_outbox
           SET attempt_count = attempt_count + 1, next_attempt_at = #{nextAttemptAt},
               last_error = #{error}, update_time = #{now}
         WHERE id = #{id} AND status = 'PENDING'
        """)
    int markRetry(@Param("id") Long id, @Param("error") String error,
                  @Param("nextAttemptAt") LocalDateTime nextAttemptAt, @Param("now") LocalDateTime now);
}

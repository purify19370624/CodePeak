package com.codeleap.problem.job;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** MySQL 中的任务、明细和 Outbox 是异步处理的唯一事实来源。 */
@Repository
public class ProblemAsyncJobRepository {

    public static final String IMPORT = "IMPORT";
    public static final String PUBLISH = "PUBLISH";

    public static final String QUEUED = "QUEUED";
    public static final String RUNNING = "RUNNING";
    public static final String SUCCEEDED = "SUCCEEDED";
    public static final String PARTIAL_SUCCEEDED = "PARTIAL_SUCCEEDED";
    public static final String FAILED = "FAILED";
    public static final String CANCEL_REQUESTED = "CANCEL_REQUESTED";
    public static final String CANCELED = "CANCELED";

    public static final String WAITING = "WAITING";
    public static final String VALIDATING = "VALIDATING";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String SKIPPED = "SKIPPED";
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    public static final String CONFLICT = "CONFLICT";

    private final JdbcTemplate jdbc;

    public ProblemAsyncJobRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<JobRecord> findJob(String jobId) {
        return jdbc.query("SELECT * FROM problem_async_job WHERE job_id = ?",
            ProblemAsyncJobRepository::mapJob, jobId).stream().findFirst();
    }

    public Optional<JobRecord> findJobForUpdate(String jobId) {
        return jdbc.query("SELECT * FROM problem_async_job WHERE job_id = ? FOR UPDATE",
            ProblemAsyncJobRepository::mapJob, jobId).stream().findFirst();
    }

    public List<JobRecord> listJobs(long userId, int limit) {
        return jdbc.query("SELECT * FROM problem_async_job WHERE created_by = ? "
            + "ORDER BY create_time DESC LIMIT ?", ProblemAsyncJobRepository::mapJob, userId, limit);
    }

    public List<JobRecord> listActiveJobs(long userId, int limit) {
        return jdbc.query("SELECT * FROM problem_async_job WHERE created_by = ? "
                + "AND status IN ('QUEUED','RUNNING','CANCEL_REQUESTED') "
                + "ORDER BY create_time DESC LIMIT ?",
            ProblemAsyncJobRepository::mapJob, userId, limit);
    }

    public Optional<JobRecord> findByIdempotency(long userId, String type, String key) {
        return jdbc.query("SELECT * FROM problem_async_job "
                + "WHERE created_by = ? AND job_type = ? AND idempotency_key = ?",
            ProblemAsyncJobRepository::mapJob, userId, type, key).stream().findFirst();
    }

    public void insertImportJob(String jobId, long userId, String idempotencyKey, String fileName,
                                String objectKey, String payloadHash, int maxAttempts,
                                LocalDateTime now) {
        jdbc.update("INSERT INTO problem_async_job "
                + "(job_id, job_type, status, created_by, idempotency_key, file_name, object_key, "
                + "payload_hash, total_count, max_attempts, next_attempt_at, create_time, update_time) "
                + "VALUES (?, 'IMPORT', 'QUEUED', ?, ?, ?, ?, ?, 0, ?, ?, ?, ?)",
            jobId, userId, idempotencyKey, fileName, objectKey, payloadHash, maxAttempts, now, now, now);
    }

    public void insertPublishJob(String jobId, long userId, String idempotencyKey, int total,
                                 int maxAttempts, LocalDateTime now) {
        jdbc.update("INSERT INTO problem_async_job "
                + "(job_id, job_type, status, created_by, idempotency_key, total_count, max_attempts, "
                + "next_attempt_at, create_time, update_time) "
                + "VALUES (?, 'PUBLISH', 'QUEUED', ?, ?, ?, ?, ?, ?, ?)",
            jobId, userId, idempotencyKey, total, maxAttempts, now, now, now);
    }

    public void insertPublishItem(String itemId, String jobId, long problemId,
                                  Long expectedVersionId, Long expectedRevision, LocalDateTime now) {
        jdbc.update("INSERT INTO problem_publish_job_item "
                + "(item_id, job_id, problem_id, expected_version_id, expected_revision, status, "
                + "create_time, update_time) VALUES (?, ?, ?, ?, ?, 'WAITING', ?, ?)",
            itemId, jobId, problemId, expectedVersionId, expectedRevision, now, now);
    }

    public void insertOutbox(String jobId, String routingKey, String payload, LocalDateTime dueAt) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("INSERT INTO problem_async_outbox "
                + "(event_id, job_id, routing_key, payload, status, attempts, next_attempt_at, "
                + "create_time, update_time) VALUES (?, ?, ?, ?, 'PENDING', 0, ?, ?, ?)",
            UUID.randomUUID().toString(), jobId, routingKey, payload, dueAt, now, now);
    }

    public boolean claimJob(String jobId, String owner, LocalDateTime now, LocalDateTime leaseUntil) {
        return jdbc.update("UPDATE problem_async_job SET status = 'RUNNING', lease_owner = ?, lease_until = ?, "
                + "attempt_count = attempt_count + 1, started_time = COALESCE(started_time, ?), "
                + "error_code = NULL, error_message = NULL, next_attempt_at = NULL, update_time = ? "
                + "WHERE job_id = ? AND ("
                + "status = 'QUEUED' "
                + "OR (status = 'RUNNING' AND lease_until < ?))",
            owner, leaseUntil, now, now, jobId, now) == 1;
    }

    public void completeImport(String jobId, int imported, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'SUCCEEDED', total_count = ?, success_count = ?, "
                + "skipped_count = 0, failed_count = 0, error_code = NULL, error_message = NULL, "
                + "lease_owner = NULL, lease_until = NULL, next_attempt_at = NULL, "
                + "finished_time = ?, update_time = ? WHERE job_id = ?",
            imported, imported, now, now, jobId);
    }

    public void failImport(String jobId, String code, String message, String reportKey,
                           LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'FAILED', "
                + "failed_count = CASE WHEN total_count = 0 THEN 1 ELSE total_count END, "
                + "error_code = ?, error_message = ?, result_object_key = ?, lease_owner = NULL, "
                + "lease_until = NULL, next_attempt_at = NULL, finished_time = ?, update_time = ? "
                + "WHERE job_id = ?",
            code, truncate(message, 2048), reportKey, now, now, jobId);
    }

    public void rescheduleJob(String jobId, String code, String message, LocalDateTime nextAt) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE problem_async_job SET status = 'QUEUED', error_code = ?, error_message = ?, "
                + "next_attempt_at = ?, lease_owner = NULL, lease_until = NULL, update_time = ? "
                + "WHERE job_id = ?",
            code, truncate(message, 2048), nextAt, now, jobId);
    }

    public void exhaustJob(String jobId, String code, String message, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'FAILED', failed_count = CASE "
                + "WHEN total_count = 0 THEN 1 ELSE total_count END, error_code = ?, error_message = ?, "
                + "lease_owner = NULL, lease_until = NULL, finished_time = ?, update_time = ? "
                + "WHERE job_id = ?",
            code, truncate(message, 2048), now, now, jobId);
    }

    public void finishCanceledJob(String jobId, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'CANCELED', lease_owner = NULL, "
                + "lease_until = NULL, next_attempt_at = NULL, finished_time = ?, update_time = ? "
                + "WHERE job_id = ? AND status = 'CANCEL_REQUESTED'", now, now, jobId);
    }

    public int cancelExpiredImportRequests(LocalDateTime now) {
        return jdbc.update("UPDATE problem_async_job SET status = 'CANCELED', "
                + "lease_owner = NULL, lease_until = NULL, next_attempt_at = NULL, "
                + "finished_time = ?, update_time = ?, error_code = 'CANCELED', "
                + "error_message = '管理员已取消任务' "
                + "WHERE job_type = 'IMPORT' AND status = 'CANCEL_REQUESTED' "
                + "AND (lease_until IS NULL OR lease_until < ?)", now, now, now);
    }

    public void startPublish(String jobId, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'RUNNING', lease_owner = NULL, lease_until = NULL, "
                + "started_time = COALESCE(started_time, ?), update_time = ? "
                + "WHERE job_id = ? AND status = 'QUEUED'", now, now, jobId);
    }

    public Optional<ItemRecord> findItem(String itemId) {
        return jdbc.query("SELECT * FROM problem_publish_job_item WHERE item_id = ?",
            ProblemAsyncJobRepository::mapItem, itemId).stream().findFirst();
    }

    public List<ItemRecord> findItems(String jobId) {
        return jdbc.query("SELECT * FROM problem_publish_job_item WHERE job_id = ? ORDER BY create_time, problem_id",
            ProblemAsyncJobRepository::mapItem, jobId);
    }

    public boolean claimItem(String itemId, String owner, LocalDateTime now, LocalDateTime leaseUntil) {
        return jdbc.update("UPDATE problem_publish_job_item SET status = 'VALIDATING', lease_owner = ?, "
                + "lease_until = ?, attempt_count = attempt_count + 1, error_code = NULL, "
                + "error_message = NULL, update_time = ? WHERE item_id = ? AND ("
                + "status = 'WAITING' OR (status = 'VALIDATING' AND lease_until < ?))",
            owner, leaseUntil, now, itemId, now) == 1;
    }

    public void setCandidate(String itemId, long versionId) {
        jdbc.update("UPDATE problem_publish_job_item SET candidate_version_id = ?, update_time = ? "
                + "WHERE item_id = ?", versionId, LocalDateTime.now(), itemId);
    }

    public void updateItemStage(String itemId, String status, LocalDateTime now) {
        jdbc.update("UPDATE problem_publish_job_item SET status = ?, update_time = ? WHERE item_id = ?",
            status, now, itemId);
    }

    public void finishItem(String itemId, String status, String code, String message,
                           LocalDateTime now) {
        jdbc.update("UPDATE problem_publish_job_item SET status = ?, error_code = ?, error_message = ?, "
                + "lease_owner = NULL, lease_until = NULL, finished_time = ?, update_time = ? "
                + "WHERE item_id = ?",
            status, code, truncate(message, 2048), now, now, itemId);
    }

    public void rescheduleItem(String itemId, String code, String message) {
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("UPDATE problem_publish_job_item SET status = 'WAITING', error_code = ?, "
                + "error_message = ?, lease_owner = NULL, lease_until = NULL, update_time = ? "
                + "WHERE item_id = ?",
            code, truncate(message, 2048), now, itemId);
    }

    public boolean retryFailedItem(String itemId, LocalDateTime now) {
        return jdbc.update("UPDATE problem_publish_job_item SET status = 'WAITING', attempt_count = 0, "
                + "error_code = NULL, error_message = NULL, finished_time = NULL, update_time = ? "
                + "WHERE item_id = ? AND status IN ('FAILED', 'CANCELED')", now, itemId) == 1;
    }

    public boolean requestCancel(String jobId, LocalDateTime now) {
        int updated = jdbc.update("UPDATE problem_async_job SET status = 'CANCEL_REQUESTED', update_time = ? "
                + "WHERE job_id = ? AND status IN ('QUEUED', 'RUNNING')", now, jobId);
        return updated == 1;
    }

    public void cancelQueuedJob(String jobId, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'CANCELED', error_code = 'CANCELED', "
                + "error_message = '管理员已取消任务', finished_time = ?, update_time = ? "
                + "WHERE job_id = ? AND status = 'CANCEL_REQUESTED'", now, now, jobId);
    }

    public void revivePublishJob(String jobId, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = 'RUNNING', failed_count = 0, "
                + "finished_time = NULL, error_code = NULL, error_message = NULL, update_time = ? "
                + "WHERE job_id = ? AND status IN ('FAILED','PARTIAL_SUCCEEDED','CANCELED')", now, jobId);
    }

    public void cancelWaiting(String jobId, LocalDateTime now) {
        jdbc.update("UPDATE problem_publish_job_item SET status = 'CANCELED', error_code = 'CANCELED', "
                + "error_message = '管理员已取消任务', finished_time = ?, update_time = ? "
                + "WHERE job_id = ? AND status = 'WAITING'", now, now, jobId);
    }

    public boolean isCancelRequested(String jobId) {
        return findJob(jobId).map(job -> CANCEL_REQUESTED.equals(job.status())).orElse(false);
    }

    public Map<String, Integer> itemStatusCounts(String jobId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) AS amount FROM problem_publish_job_item "
                + "WHERE job_id = ? GROUP BY status",
            (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                counts.put(rs.getString("status"), rs.getInt("amount")), jobId);
        return counts;
    }

    public boolean hasActiveItems(String jobId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM problem_publish_job_item "
            + "WHERE job_id = ? AND status IN ('WAITING','VALIDATING','PUBLISHING')", Integer.class, jobId);
        return count != null && count > 0;
    }

    public void finishPublishAggregate(String jobId, String status, int success, int skipped,
                                       int failed, LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET status = ?, success_count = ?, skipped_count = ?, "
                + "failed_count = ?, lease_owner = NULL, lease_until = NULL, "
                + "finished_time = ?, update_time = ?, "
                + "error_message = CASE WHEN ? = 0 THEN NULL ELSE error_message END WHERE job_id = ?",
            status, success, skipped, failed, now, now, failed, jobId);
    }

    public void updatePublishProgress(String jobId, int success, int skipped, int failed,
                                      LocalDateTime now) {
        jdbc.update("UPDATE problem_async_job SET success_count = ?, skipped_count = ?, failed_count = ?, "
                + "update_time = ? WHERE job_id = ?", success, skipped, failed, now, jobId);
    }

    public List<OutboxRecord> claimDueOutbox(LocalDateTime now, int limit) {
        jdbc.update("UPDATE problem_async_outbox SET status = 'PENDING', update_time = ? "
            + "WHERE status = 'SENDING' AND update_time < ?", now, now.minusMinutes(5));
        List<String> ids = jdbc.query("SELECT event_id FROM problem_async_outbox "
                + "WHERE status = 'PENDING' AND next_attempt_at <= ? ORDER BY next_attempt_at LIMIT ?",
            (rs, rowNum) -> rs.getString(1), now, limit);
        List<OutboxRecord> claimed = new ArrayList<>();
        for (String id : ids) {
            if (jdbc.update("UPDATE problem_async_outbox SET status = 'SENDING', update_time = ? "
                + "WHERE event_id = ? AND status = 'PENDING'", now, id) == 1) {
                jdbc.query("SELECT * FROM problem_async_outbox WHERE event_id = ?",
                    ProblemAsyncJobRepository::mapOutbox, id).stream().findFirst().ifPresent(claimed::add);
            }
        }
        return claimed;
    }

    public void markOutboxSent(String eventId) {
        jdbc.update("UPDATE problem_async_outbox SET status = 'SENT', update_time = ? WHERE event_id = ?",
            LocalDateTime.now(), eventId);
    }

    public void markOutboxRetry(String eventId, String error, LocalDateTime nextAt) {
        jdbc.update("UPDATE problem_async_outbox SET status = 'PENDING', attempts = attempts + 1, "
                + "next_attempt_at = ?, update_time = ? WHERE event_id = ?",
            nextAt, LocalDateTime.now(), eventId);
    }

    public List<ItemRecord> pageItems(String jobId, String status, int offset, int limit) {
        if (status == null || status.isBlank()) {
            return jdbc.query("SELECT * FROM problem_publish_job_item WHERE job_id = ? "
                    + "ORDER BY create_time, problem_id LIMIT ? OFFSET ?",
                ProblemAsyncJobRepository::mapItem, jobId, limit, offset);
        }
        return jdbc.query("SELECT * FROM problem_publish_job_item WHERE job_id = ? AND status = ? "
                + "ORDER BY create_time, problem_id LIMIT ? OFFSET ?",
            ProblemAsyncJobRepository::mapItem, jobId, status, limit, offset);
    }

    /** 返回需要重新投递的 Import job ID 或 "jobId|itemId" 发布明细。 */
    public List<String> recoverStaleWork(LocalDateTime now, LocalDateTime staleBefore) {
        List<String> work = new ArrayList<>();
        List<JobRecord> staleImports = jdbc.query("SELECT * FROM problem_async_job WHERE job_type = 'IMPORT' "
                + "AND ((status = 'QUEUED' AND next_attempt_at <= ? AND update_time < ?) "
                + "OR (status = 'RUNNING' AND lease_until < ?)) LIMIT 50",
            ProblemAsyncJobRepository::mapJob, now, staleBefore, now);
        for (JobRecord job : staleImports) {
            int changed;
            if (RUNNING.equals(job.status())) {
                changed = jdbc.update("UPDATE problem_async_job SET status = 'QUEUED', lease_owner = NULL, "
                        + "lease_until = NULL, next_attempt_at = ?, update_time = ? "
                        + "WHERE job_id = ? AND status = 'RUNNING' AND lease_until < ?",
                    now, now, job.jobId(), now);
            } else {
                changed = jdbc.update("UPDATE problem_async_job SET update_time = ? WHERE job_id = ? "
                    + "AND status = 'QUEUED' AND update_time < ?", now, job.jobId(), staleBefore);
            }
            if (changed == 1) work.add(job.jobId());
        }
        List<String> staleItems = jdbc.query("SELECT item_id, job_id FROM problem_publish_job_item "
                + "WHERE (status = 'WAITING' AND update_time < ?) "
                + "OR (status IN ('VALIDATING','PUBLISHING') AND lease_until < ?) LIMIT 100",
            (rs, rowNum) -> rs.getString("job_id") + "|" + rs.getString("item_id"),
            staleBefore, now);
        for (String value : staleItems) {
            String[] parts = value.split("\\|", 2);
            int changed = jdbc.update("UPDATE problem_publish_job_item SET status = 'WAITING', "
                    + "lease_owner = NULL, lease_until = NULL, update_time = ? WHERE item_id = ? "
                    + "AND ((status = 'WAITING' AND update_time < ?) "
                    + "OR (status IN ('VALIDATING','PUBLISHING') AND lease_until < ?))",
                now, parts[1], staleBefore, now);
            if (changed == 1) work.add(value);
        }
        return work;
    }

    public int countItems(String jobId, String status) {
        Integer count;
        if (status == null || status.isBlank()) {
            count = jdbc.queryForObject("SELECT COUNT(*) FROM problem_publish_job_item WHERE job_id = ?",
                Integer.class, jobId);
        } else {
            count = jdbc.queryForObject("SELECT COUNT(*) FROM problem_publish_job_item "
                + "WHERE job_id = ? AND status = ?", Integer.class, jobId, status);
        }
        return count == null ? 0 : count;
    }

    private static JobRecord mapJob(ResultSet rs, int rowNum) throws SQLException {
        return new JobRecord(
            rs.getString("job_id"), rs.getString("job_type"), rs.getString("status"),
            rs.getLong("created_by"), rs.getString("idempotency_key"), rs.getString("file_name"),
            rs.getString("object_key"), rs.getString("payload_hash"), rs.getInt("total_count"),
            rs.getInt("success_count"), rs.getInt("skipped_count"), rs.getInt("failed_count"),
            rs.getInt("attempt_count"), rs.getInt("max_attempts"), dateTime(rs, "next_attempt_at"),
            rs.getString("lease_owner"), dateTime(rs, "lease_until"), rs.getString("error_code"),
            rs.getString("error_message"), rs.getString("result_object_key"),
            dateTime(rs, "create_time"), dateTime(rs, "update_time"),
            dateTime(rs, "started_time"), dateTime(rs, "finished_time"));
    }

    private static ItemRecord mapItem(ResultSet rs, int rowNum) throws SQLException {
        return new ItemRecord(
            rs.getString("item_id"), rs.getString("job_id"), rs.getLong("problem_id"),
            nullableLong(rs, "expected_version_id"), nullableLong(rs, "expected_revision"),
            nullableLong(rs, "candidate_version_id"),
            rs.getString("status"), rs.getString("error_code"), rs.getString("error_message"),
            rs.getInt("attempt_count"), rs.getString("lease_owner"),
            dateTime(rs, "lease_until"), dateTime(rs, "create_time"),
            dateTime(rs, "update_time"), dateTime(rs, "finished_time"));
    }

    private static OutboxRecord mapOutbox(ResultSet rs, int rowNum) throws SQLException {
        return new OutboxRecord(rs.getString("event_id"), rs.getString("job_id"),
            rs.getString("routing_key"), rs.getString("payload"), rs.getString("status"),
            rs.getInt("attempts"), dateTime(rs, "next_attempt_at"));
    }

    private static LocalDateTime dateTime(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    public record JobRecord(String jobId, String type, String status, long createdBy,
                            String idempotencyKey, String fileName, String objectKey, String payloadHash,
                            int totalCount, int successCount, int skippedCount, int failedCount,
                            int attemptCount, int maxAttempts, LocalDateTime nextAttemptAt,
                            String leaseOwner, LocalDateTime leaseUntil, String errorCode,
                            String errorMessage, String resultObjectKey, LocalDateTime createTime,
                            LocalDateTime updateTime, LocalDateTime startedTime,
                            LocalDateTime finishedTime) {
        public boolean terminal() {
            return List.of(SUCCEEDED, PARTIAL_SUCCEEDED, FAILED, CANCELED).contains(status);
        }
    }

    public record ItemRecord(String itemId, String jobId, long problemId, Long expectedVersionId,
                             Long expectedRevision, Long candidateVersionId, String status, String errorCode,
                             String errorMessage, int attemptCount, String leaseOwner,
                             LocalDateTime leaseUntil, LocalDateTime createTime,
                             LocalDateTime updateTime, LocalDateTime finishedTime) {
        public boolean terminal() {
            return List.of(PUBLISHED, SKIPPED, VALIDATION_FAILED, CONFLICT, FAILED, CANCELED)
                .contains(status);
        }
    }

    public record OutboxRecord(String eventId, String jobId, String routingKey, String payload,
                               String status, int attempts, LocalDateTime nextAttemptAt) {
    }
}

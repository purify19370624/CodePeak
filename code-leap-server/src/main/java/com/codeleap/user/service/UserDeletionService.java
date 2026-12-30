package com.codeleap.user.service;

import java.util.ArrayList;
import java.util.List;

import com.codeleap.common.BizException;
import com.codeleap.problem.job.ProblemJobObjectStore;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Permanently removes a user and all database rows, files, and caches owned by that user. */
@Service
public class UserDeletionService {

    private final JdbcTemplate jdbc;
    private final UserCacheCleanupService cacheCleanup;
    private final AvatarStorageService avatarStorage;
    private final ProblemJobObjectStore jobObjectStore;

    public UserDeletionService(JdbcTemplate jdbc, UserCacheCleanupService cacheCleanup,
                               AvatarStorageService avatarStorage, ProblemJobObjectStore jobObjectStore) {
        this.jdbc = jdbc;
        this.cacheCleanup = cacheCleanup;
        this.avatarStorage = avatarStorage;
        this.jobObjectStore = jobObjectStore;
    }

    @Transactional
    public void delete(Long userId, Long operatorId) {
        if (userId == null) {
            throw new BizException(HttpStatus.NOT_FOUND, "用户不存在");
        }
        if (userId.equals(operatorId)) {
            throw new BizException("不能删除自己");
        }
        UserSnapshot user = lockUser(userId);
        Integer adminRoleCount = jdbc.queryForObject("""
            SELECT COUNT(*)
              FROM sys_user_role ur
              JOIN sys_role r ON r.id = ur.role_id
             WHERE ur.user_id = ? AND r.role_code = 'ADMIN'
            """, Integer.class, userId);
        if (adminRoleCount != null && adminRoleCount > 0) {
            throw new BizException("不能删除管理员账号");
        }
        List<String> sessionIds = jdbc.queryForList(
            "SELECT id FROM user_session WHERE user_id = ?", String.class, userId);
        List<String> judgeTicketIds = jdbc.queryForList(
            "SELECT admission_ticket FROM judge_submission "
                + "WHERE user_id = ? AND admission_ticket IS NOT NULL",
            String.class, userId);
        List<String> storedObjectKeys = jobObjectKeys(userId);

        deleteJudgeData(userId);
        deleteSolutionData(userId);
        deleteActivityData(userId);
        deleteFavoriteData(userId);
        deleteRecommendationData(userId);
        deleteProblemJobs(userId);
        jdbc.update("DELETE FROM user_session WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
        int deleted = jdbc.update("DELETE FROM sys_user WHERE id = ? AND deleted = 0", userId);
        if (deleted != 1) {
            throw new BizException(HttpStatus.NOT_FOUND, "用户不存在");
        }

        afterCommit(() -> {
            cacheCleanup.purgeUser(userId, user.username(), user.email(), sessionIds, judgeTicketIds);
            avatarStorage.deleteByUrl(user.avatar());
            for (String objectKey : storedObjectKeys) {
                jobObjectStore.delete(objectKey);
            }
        });
    }

    private UserSnapshot lockUser(Long userId) {
        List<UserSnapshot> users = jdbc.query("""
                SELECT username, email, avatar
                  FROM sys_user
                 WHERE id = ? AND deleted = 0
                   FOR UPDATE
                """, (rs, rowNum) -> new UserSnapshot(
                    rs.getString("username"), rs.getString("email"), rs.getString("avatar")), userId);
        if (users.isEmpty()) {
            throw new BizException(HttpStatus.NOT_FOUND, "用户不存在");
        }
        return users.get(0);
    }

    private void deleteJudgeData(Long userId) {
        jdbc.update("DELETE FROM judge_case_result WHERE submission_id IN "
            + "(SELECT id FROM judge_submission WHERE user_id = ?)", userId);
        jdbc.update("DELETE FROM learning_event WHERE user_id = ? OR submission_id IN "
            + "(SELECT id FROM judge_submission WHERE user_id = ?)", userId, userId);
        jdbc.update("DELETE FROM judge_submission WHERE user_id = ?", userId);
    }

    private void deleteSolutionData(Long userId) {
        String authoredSolutions = "SELECT id FROM problem_solution_post WHERE user_id = ?";
        jdbc.update("DELETE FROM problem_solution_like WHERE user_id = ? "
            + "OR solution_id IN (" + authoredSolutions + ")", userId, userId);
        jdbc.update("DELETE FROM problem_solution_view WHERE viewer_user_id = ? "
            + "OR solution_id IN (" + authoredSolutions + ")", userId, userId);
        jdbc.update("DELETE FROM problem_solution_post WHERE user_id = ?", userId);
    }

    private void deleteActivityData(Long userId) {
        jdbc.update("DELETE FROM user_activity_event WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM user_activity_daily WHERE user_id = ?", userId);
    }

    private void deleteFavoriteData(Long userId) {
        jdbc.update("DELETE FROM problem_favorite_item WHERE user_id = ? "
            + "OR folder_id IN (SELECT id FROM problem_favorite_folder WHERE user_id = ?)",
            userId, userId);
        jdbc.update("DELETE FROM user_problem_favorite WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM problem_favorite_folder WHERE user_id = ?", userId);
    }

    private void deleteProblemJobs(Long userId) {
        String ownedJobs = "SELECT job_id FROM problem_async_job WHERE created_by = ?";
        jdbc.update("DELETE FROM problem_publish_job_item WHERE job_id IN (" + ownedJobs + ")", userId);
        jdbc.update("DELETE FROM problem_async_outbox WHERE job_id IN (" + ownedJobs + ")", userId);
        jdbc.update("DELETE FROM problem_async_payload WHERE object_key IN ("
            + "SELECT object_key FROM problem_async_job WHERE created_by = ? AND object_key IS NOT NULL "
            + "UNION SELECT result_object_key FROM problem_async_job "
            + "WHERE created_by = ? AND result_object_key IS NOT NULL)", userId, userId);
        jdbc.update("DELETE FROM problem_async_job WHERE created_by = ?", userId);
    }

    private void deleteRecommendationData(Long userId) {
        jdbc.update("DELETE FROM recommendation_refresh_task WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM user_recommendation_snapshot WHERE user_id = ?", userId);
    }

    private List<String> jobObjectKeys(Long userId) {
        List<String> keys = new ArrayList<>(jdbc.queryForList("""
            SELECT object_key FROM problem_async_job
             WHERE created_by = ? AND object_key IS NOT NULL
            UNION
            SELECT result_object_key FROM problem_async_job
             WHERE created_by = ? AND result_object_key IS NOT NULL
            """, String.class, userId, userId));
        return keys;
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
            && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    private record UserSnapshot(String username, String email, String avatar) {
    }
}

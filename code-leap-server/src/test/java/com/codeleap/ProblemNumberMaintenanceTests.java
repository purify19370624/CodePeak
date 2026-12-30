package com.codeleap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.codeleap.problem.service.ProblemNumberMaintenance;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:code_leap_number_maintenance;MODE=MySQL;DB_CLOSE_DELAY=-1")
@ActiveProfiles("test")
class ProblemNumberMaintenanceTests {

    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ProblemNumberMaintenance maintenance;

    @Test
    void clearsLegacyDraftNumbersAndCompactsPublishedNumbers() {
        jdbc.execute("ALTER TABLE problem ADD CONSTRAINT uk_problem_no UNIQUE (problem_no)");
        int publishedBefore = jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem WHERE deleted = 0 AND published_version_id IS NOT NULL",
            Integer.class);
        int maxNo = jdbc.queryForObject(
            "SELECT COALESCE(MAX(problem_no), 0) FROM problem WHERE deleted = 0", Integer.class);

        long publishedOne = insertProblem("旧题号修复已发布一", maxNo + 20, 9_000_001L);
        long publishedTwo = insertProblem("旧题号修复已发布二", maxNo + 21, 9_000_002L);
        long draft = insertProblem("旧题号修复草稿", maxNo + 22, null);
        long deleted = insertProblem("旧题号修复已删除", maxNo + 23, null);
        jdbc.update("UPDATE problem SET deleted = 1 WHERE id = ?", deleted);

        maintenance.repairLegacyNumbers();

        assertEquals(publishedBefore + 1, problemNo(publishedOne));
        assertEquals(publishedBefore + 2, problemNo(publishedTwo));
        assertTrue(problemNo(draft) < 0);
        assertTrue(problemNo(deleted) < 0);
        assertNotEquals(problemNo(draft), problemNo(deleted));
        assertEquals(0, jdbc.queryForObject(
            "SELECT COUNT(*) FROM problem WHERE "
                + "(published_version_id IS NULL AND problem_no >= 0) "
                + "OR (deleted <> 0 AND problem_no >= 0) "
                + "OR (deleted = 0 AND published_version_id IS NOT NULL AND problem_no <= 0)",
            Integer.class));

        maintenance.repairLegacyNumbers();
        assertEquals(publishedBefore + 1, problemNo(publishedOne));
        assertTrue(problemNo(draft) < 0);
        assertTrue(problemNo(deleted) < 0);
    }

    private long insertProblem(String title, int problemNo, Long publishedVersionId) {
        String sql = "INSERT INTO problem "
            + "(problem_no, title, difficulty, problem_type, skill_category, published_version_id) "
            + "VALUES (?, ?, 1, 'PROGRAMMING', 'ALGORITHM', ?)";
        org.springframework.jdbc.support.GeneratedKeyHolder keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(connection -> {
            java.sql.PreparedStatement ps = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, problemNo);
            ps.setString(2, title);
            ps.setObject(3, publishedVersionId);
            return ps;
        }, keys);
        return ((Number) keys.getKeys().get("ID")).longValue();
    }

    private int problemNo(long problemId) {
        return jdbc.queryForObject("SELECT problem_no FROM problem WHERE id = ?", Integer.class, problemId);
    }
}

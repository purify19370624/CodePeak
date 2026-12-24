package com.codeleap.support;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

/** 在不启动外部判题服务的情况下生成不可变快照，供公开读取和判题流程测试使用。 */
public final class ProblemVersionTestSupport {

    private ProblemVersionTestSupport() {
    }

    public static long publishCurrent(JdbcTemplate jdbc, long problemId) {
        jdbc.update("UPDATE problem_version SET status = 'RETIRED' WHERE problem_id = ? AND status = 'PUBLISHED'", problemId);
        Map<String, Object> problem = jdbc.queryForMap("SELECT * FROM problem WHERE id = ?", problemId);
        List<Map<String, Object>> answers = jdbc.queryForList(
            "SELECT reference_answer FROM problem_answer WHERE problem_id = ?", problemId);
        String referenceAnswer = answers.isEmpty() ? "测试参考思路" : String.valueOf(answers.get(0).get("reference_answer"));
        Integer versionNo = jdbc.queryForObject(
            "SELECT COALESCE(MAX(version_no), 0) + 1 FROM problem_version WHERE problem_id = ?",
            Integer.class, problemId);
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO problem_version
                    (problem_id, version_no, status, title, difficulty, problem_type, description,
                     input_desc, output_desc, sample_input, sample_output, time_complexity, space_complexity,
                     time_limit_ms, memory_limit_mb, reference_answer, validation_status, validation_message,
                     create_time, published_at)
                VALUES (?, ?, 'PUBLISHED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'LEGACY', '测试快照', ?, ?)
                """, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, problemId);
            ps.setInt(2, versionNo);
            ps.setString(3, String.valueOf(problem.get("title")));
            ps.setInt(4, ((Number) problem.get("difficulty")).intValue());
            ps.setString(5, String.valueOf(problem.get("problem_type")));
            ps.setObject(6, problem.get("description"));
            ps.setObject(7, problem.get("input_desc"));
            ps.setObject(8, problem.get("output_desc"));
            ps.setObject(9, problem.get("sample_input"));
            ps.setObject(10, problem.get("sample_output"));
            ps.setObject(11, problem.get("time_complexity"));
            ps.setObject(12, problem.get("space_complexity"));
            ps.setInt(13, ((Number) problem.get("time_limit_ms")).intValue());
            ps.setInt(14, ((Number) problem.get("memory_limit_mb")).intValue());
            ps.setString(15, referenceAnswer);
            ps.setObject(16, LocalDateTime.now());
            ps.setObject(17, LocalDateTime.now());
            return ps;
        }, keys);
        long versionId = ((Number) keys.getKeys().get("ID")).longValue();
        List<Map<String, Object>> cases = jdbc.queryForList(
            "SELECT input, output FROM problem_test_case WHERE problem_id = ? ORDER BY id", problemId);
        int caseNo = 1;
        for (Map<String, Object> item : cases) {
            jdbc.update("INSERT INTO problem_version_test_case (version_id, case_no, input, output) VALUES (?, ?, ?, ?)",
                versionId, caseNo++, item.get("input"), item.get("output"));
        }
        jdbc.update("""
            INSERT INTO problem_version_template (version_id, language, code)
            SELECT ?, language, code FROM problem_template WHERE problem_id = ?
            """, versionId, problemId);
        jdbc.update("""
            INSERT INTO problem_version_tag (version_id, tag_id, tag_name)
            SELECT ?, t.id, t.name FROM problem_tag pt JOIN knowledge_tag t ON t.id = pt.tag_id
            WHERE pt.problem_id = ?
            """, versionId, problemId);
        jdbc.update("""
            INSERT INTO problem_version_hint (version_id, hint_no, content)
            SELECT ?, hint_no, content FROM problem_hint WHERE problem_id = ?
            """, versionId, problemId);
        jdbc.update("""
            INSERT INTO problem_version_reference_solution (version_id, language, code)
            SELECT ?, language, code FROM problem_reference_solution WHERE problem_id = ?
            """, versionId, problemId);
        Integer problemNo = jdbc.queryForObject(
            "SELECT problem_no FROM problem WHERE id = ?", Integer.class, problemId);
        if (problemNo == null || problemNo <= 0) {
            Integer nextProblemNo = jdbc.queryForObject(
                "SELECT COALESCE(MAX(problem_no), 0) + 1 FROM problem WHERE published_version_id IS NOT NULL",
                Integer.class);
            jdbc.update("UPDATE problem SET problem_no = ? WHERE id = ?", nextProblemNo, problemId);
        }
        jdbc.update("UPDATE problem SET published_version_id = ? WHERE id = ?", versionId, problemId);
        return versionId;
    }
}

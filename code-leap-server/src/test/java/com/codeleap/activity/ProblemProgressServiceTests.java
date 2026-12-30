package com.codeleap.activity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ProblemProgressServiceTests {

    @Autowired
    ProblemProgressService service;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void countsDistinctSolvedProblemsByDifficultyAndSubmissionPassRate() {
        long userId = 9_911_001L;
        ProblemProgressVO before = service.get(userId);
        long easy = 9_920_001L;
        long medium = 9_920_002L;
        long hard = 9_920_003L;
        insertProblem(easy, "进度简单题", 1, 1, "DATA_STRUCTURE");
        insertProblem(medium, "进度中等题", 2, 1, "ALGORITHM");
        insertProblem(hard, "进度困难题", 3, 1, "DESIGN");
        insertProblem(9_920_004L, "进度未发布题", 1, 0, "ALGORITHM");
        insertTag(9_930_001L, "进度数组");
        insertTag(9_930_002L, "进度动态规划");
        insertProblemTag(easy, 9_930_001L);
        insertProblemTag(medium, 9_930_002L);
        insertSubmission(userId, easy, "AC");
        insertSubmission(userId, easy, "AC");
        insertSubmission(userId, easy, "WA");
        insertSubmission(userId, medium, "WA");
        insertSubmission(userId, medium, "AC");

        ProblemProgressVO result = service.get(userId);

        assertThat(result.totalProblems() - before.totalProblems()).isEqualTo(3);
        assertThat(result.solvedProblems() - before.solvedProblems()).isEqualTo(2);
        assertThat(result.totalEasy() - before.totalEasy()).isEqualTo(1);
        assertThat(result.solvedEasy() - before.solvedEasy()).isEqualTo(1);
        assertThat(result.totalMedium() - before.totalMedium()).isEqualTo(1);
        assertThat(result.solvedMedium() - before.solvedMedium()).isEqualTo(1);
        assertThat(result.totalHard() - before.totalHard()).isEqualTo(1);
        assertThat(result.solvedHard() - before.solvedHard()).isZero();
        assertThat(result.totalSubmissions()).isEqualTo(5);
        assertThat(result.acceptedSubmissions()).isEqualTo(3);
        assertThat(result.passRate()).isEqualTo(60.0);
        assertThat(result.languages()).extracting(LanguageProgressVO::language)
            .startsWith("cpp", "java", "python");
        assertThat(result.languages().get(0).solvedCount()).isEqualTo(2);
        assertThat(result.skills()).extracting(SkillProgressVO::name)
            .contains("进度数组", "进度动态规划");
        assertThat(result.skillRadar().dataStructures()).isEqualTo(1);
        assertThat(result.skillRadar().algorithms()).isEqualTo(1);
    }

    private void insertProblem(long id, String title, int difficulty, int published, String skillCategory) {
        Long versionId = published == 1 ? id + 10_000 : null;
        jdbc.update("""
            INSERT INTO problem
                (id, title, difficulty, problem_type, skill_category, time_limit_ms, memory_limit_mb,
                 published_version_id, deleted)
            VALUES (?, ?, ?, 'PROGRAMMING', ?, 1000, 256, ?, 0)
            """, id, title, difficulty, skillCategory, versionId);
        if (versionId != null) {
            jdbc.update("""
                INSERT INTO problem_version
                    (id, problem_id, version_no, status, title, difficulty, problem_type, skill_category,
                     time_limit_ms, memory_limit_mb, reference_answer, validation_status, published_at)
                VALUES (?, ?, 1, 'PUBLISHED', ?, ?, 'PROGRAMMING', ?, 1000, 256,
                        'reference', 'PASSED', CURRENT_TIMESTAMP)
                """, versionId, id, title, difficulty, skillCategory);
        }
    }

    private void insertSubmission(long userId, long problemId, String status) {
        jdbc.update("""
            INSERT INTO judge_submission
                (user_id, problem_id, language, code, status, create_time)
            VALUES (?, ?, 'cpp', 'int main(){}', ?, CURRENT_TIMESTAMP)
            """, userId, problemId, status);
    }

    private void insertTag(long id, String name) {
        jdbc.update("INSERT INTO knowledge_tag (id, name, description) VALUES (?, ?, '')", id, name);
    }

    private void insertProblemTag(long problemId, long tagId) {
        jdbc.update("INSERT INTO problem_tag (problem_id, tag_id) VALUES (?, ?)", problemId, tagId);
    }
}

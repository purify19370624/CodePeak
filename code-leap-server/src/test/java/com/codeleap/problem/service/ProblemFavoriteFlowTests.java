package com.codeleap.problem.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class ProblemFavoriteFlowTests {

    @Autowired
    private ProblemFavoriteService favoriteService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void favoriteListAndRemovalArePersistentAndIdempotent() {
        long userId = 8_840_001L;
        long problemId = 8_840_002L;
        long versionId = 8_840_003L;
        jdbc.update("""
            INSERT INTO problem
                (id, title, difficulty, problem_type, time_limit_ms, memory_limit_mb, published_version_id, deleted)
            VALUES (?, '收藏题', 2, 'PROGRAMMING', 1000, 256, ?, 0)
            """, problemId, versionId);
        jdbc.update("""
            INSERT INTO problem_version
                (id, problem_id, version_no, status, title, difficulty, problem_type,
                 time_limit_ms, memory_limit_mb, reference_answer, validation_status, published_at)
            VALUES (?, ?, 1, 'PUBLISHED', '收藏题', 2, 'PROGRAMMING', 1000, 256, 'reference', 'PASSED', CURRENT_TIMESTAMP)
            """, versionId, problemId);

        favoriteService.add(userId, problemId);
        favoriteService.add(userId, problemId);
        var customFolder = favoriteService.createFolder(userId, "面试高频");
        favoriteService.addToFolder(userId, customFolder.id(), problemId);

        assertThat(favoriteService.list(userId)).singleElement()
            .satisfies(item -> {
                assertThat(item.id()).isEqualTo(problemId);
                assertThat(item.title()).isEqualTo("收藏题");
            });
        assertThat(favoriteService.folders(userId))
            .extracting(folder -> folder.name() + ":" + folder.problemCount())
            .contains("默认收藏夹:1", "面试高频:1");
        favoriteService.removeFromFolder(userId, customFolder.id(), problemId);
        assertThat(favoriteService.folders(userId).stream()
            .filter(folder -> folder.id().equals(customFolder.id()))
            .findFirst().orElseThrow().problems()).isEmpty();
        favoriteService.addToFolder(userId, customFolder.id(), problemId);
        assertThatThrownBy(() -> favoriteService.deleteFolder(userId + 1, customFolder.id()))
            .hasMessage("收藏夹不存在");
        favoriteService.deleteFolder(userId, customFolder.id());
        Long defaultFolderId = favoriteService.folders(userId).get(0).id();
        assertThat(favoriteService.folders(userId))
            .extracting(folder -> folder.name() + ":" + folder.problemCount())
            .containsExactly("默认收藏夹:1");
        favoriteService.deleteFolder(userId, defaultFolderId);
        assertThat(favoriteService.list(userId)).isEmpty();
        assertThat(favoriteService.folders(userId)).isEmpty();
        favoriteService.add(userId, problemId);
        assertThat(favoriteService.folders(userId))
            .extracting(folder -> folder.name() + ":" + folder.problemCount())
            .containsExactly("默认收藏夹:1");
        favoriteService.remove(userId, problemId);
        assertThat(favoriteService.list(userId)).isEmpty();
    }
}

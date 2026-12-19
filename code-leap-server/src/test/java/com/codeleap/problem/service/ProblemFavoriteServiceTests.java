package com.codeleap.problem.service;

import java.util.List;

import com.codeleap.common.BizException;
import com.codeleap.problem.dto.FavoriteFolderItemRow;
import com.codeleap.problem.dto.FavoriteFolderSummaryRow;
import com.codeleap.problem.mapper.ProblemFavoriteMapper;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProblemFavoriteServiceTests {

    @Test
    void foldersContainOnlyItemsBelongingToEachFolder() {
        ProblemFavoriteMapper mapper = mock(ProblemFavoriteMapper.class);
        when(mapper.countFolders(3L)).thenReturn(1);
        when(mapper.selectFolders(3L)).thenReturn(List.of(
            folder(10L, "图论"), folder(11L, "动态规划")));
        when(mapper.selectFolderItems(3L)).thenReturn(List.of(item(10L, 1L, "图论题")));

        var folders = new ProblemFavoriteService(mapper).folders(3L);

        assertThat(folders).hasSize(2);
        assertThat(folders.get(0).problemCount()).isEqualTo(1);
        assertThat(folders.get(0).problems().get(0).id()).isEqualTo(1L);
        assertThat(folders.get(1).problems()).isEmpty();
    }

    @Test
    void addingProblemRequiresOwnedFolderAndPublishedProblem() {
        ProblemFavoriteMapper mapper = mock(ProblemFavoriteMapper.class);
        ProblemFavoriteService service = new ProblemFavoriteService(mapper);
        when(mapper.countOwnedFolder(3L, 10L)).thenReturn(1);
        when(mapper.countPublished(9L)).thenReturn(1);

        service.addToFolder(3L, 10L, 9L);

        verify(mapper).insertItemIgnore(3L, 10L, 9L);
        when(mapper.countOwnedFolder(3L, 99L)).thenReturn(0);
        assertThatThrownBy(() -> service.addToFolder(3L, 99L, 9L))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(mapper, never()).insertItemIgnore(3L, 99L, 9L);
    }

    @Test
    void createsTrimmedFolderAndReturnsExistingOnDuplicateName() {
        ProblemFavoriteMapper mapper = mock(ProblemFavoriteMapper.class);
        when(mapper.selectFolderByName(3L, "面试高频"))
            .thenReturn(folder(12L, "面试高频"));

        var created = new ProblemFavoriteService(mapper).createFolder(3L, "  面试高频  ");

        assertThat(created.id()).isEqualTo(12L);
        assertThat(created.name()).isEqualTo("面试高频");
        verify(mapper).insertFolderIgnore(3L, "面试高频");
    }

    private static FavoriteFolderSummaryRow folder(long id, String name) {
        FavoriteFolderSummaryRow row = new FavoriteFolderSummaryRow();
        row.setId(id);
        row.setName(name);
        return row;
    }

    private static FavoriteFolderItemRow item(long folderId, long id, String title) {
        FavoriteFolderItemRow row = new FavoriteFolderItemRow();
        row.setFolderId(folderId);
        row.setId(id);
        row.setTitle(title);
        row.setDifficulty(2);
        row.setType("PROGRAMMING");
        return row;
    }
}

package com.codeleap.problem.dto;

import java.util.List;

public record FavoriteFolderVO(
        Long id,
        String name,
        int problemCount,
        List<FavoriteProblemVO> problems) {
}

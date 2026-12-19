package com.codeleap.problem.dto;

public record FavoriteProblemVO(
        Long id,
        Integer problemNo,
        String title,
        Integer difficulty,
        String type) {
}

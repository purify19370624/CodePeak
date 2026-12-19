package com.codeleap.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateFavoriteFolderRequest(
        @NotBlank(message = "收藏夹名称不能为空")
        @Size(max = 50, message = "收藏夹名称不能超过 50 个字符")
        String name) {
}

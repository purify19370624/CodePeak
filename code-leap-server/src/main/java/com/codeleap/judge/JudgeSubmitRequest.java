package com.codeleap.judge;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record JudgeSubmitRequest(
    @NotNull(message = "题目不能为空") Long problemId,
    @NotBlank(message = "语言不能为空") String language,
    @NotBlank(message = "代码不能为空") @Size(max = 65536, message = "代码最长 65536 字符") String code
) {
}

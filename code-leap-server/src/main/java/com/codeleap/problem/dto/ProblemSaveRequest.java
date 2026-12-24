package com.codeleap.problem.dto;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 新增/修改题目：标签和代码模板随题目整体提交，PUT 语义是整体替换。 */
public record ProblemSaveRequest(
    @NotBlank(message = "标题不能为空") @Size(max = 200, message = "标题最长 200") String title,
    @NotNull(message = "难度不能为空") @Min(value = 1, message = "难度只能是 1/2/3") @Max(value = 3, message = "难度只能是 1/2/3") Integer difficulty,
    @NotBlank(message = "题型不能为空") String type,
    String skillCategory,
    String description,
    String inputDesc,
    String outputDesc,
    String sampleInput,
    String sampleOutput,
    @Size(max = 50, message = "时间复杂度最长 50") String timeComplexity,
    @Size(max = 50, message = "空间复杂度最长 50") String spaceComplexity,
    List<Long> tagIds,
    List<@Valid TemplateItem> templates,
    @Min(value = 100, message = "时间限制至少 100ms") @Max(value = 10000, message = "时间限制最多 10000ms") Integer timeLimitMs,
    @Min(value = 16, message = "内存限制至少 16MB") @Max(value = 1024, message = "内存限制最多 1024MB") Integer memoryLimitMb,
    @NotBlank(message = "参考答案不能为空") @Size(max = 100000, message = "参考答案最长 100000 个字符") String referenceAnswer,
    @NotNull(message = "五语言参考答案不能为空") Map<String, String> referenceSolutions,
    @Size(max = 5, message = "解题提示最多 5 条") List<@Size(max = 500, message = "单条提示最长 500 个字符") String> hints
) {
}

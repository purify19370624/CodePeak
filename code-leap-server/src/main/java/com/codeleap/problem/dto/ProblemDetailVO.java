package com.codeleap.problem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.problem.entity.Problem;

/** 题目详情：普通用户可读，不含隐藏测试用例。 */
public record ProblemDetailVO(
    Long id,
    String title,
    Integer difficulty,
    String type,
    String description,
    String inputDesc,
    String outputDesc,
    String sampleInput,
    String sampleOutput,
    String timeComplexity,
    String spaceComplexity,
    Integer timeLimitMs,
    Integer memoryLimitMb,
    LocalDateTime createTime,
    LocalDateTime updateTime,
    List<TagVO> tags,
    List<TemplateVO> templates
) {

    public static ProblemDetailVO of(Problem p, List<TagVO> tags, List<TemplateVO> templates) {
        return new ProblemDetailVO(p.getId(), p.getTitle(), p.getDifficulty(), p.getProblemType(),
            p.getDescription(), p.getInputDesc(), p.getOutputDesc(), p.getSampleInput(), p.getSampleOutput(),
            p.getTimeComplexity(), p.getSpaceComplexity(), p.getTimeLimitMs(), p.getMemoryLimitMb(),
            p.getCreateTime(), p.getUpdateTime(), tags, templates);
    }
}

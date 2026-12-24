package com.codeleap.problem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.version.ProblemVersion;

/** 题目详情：普通用户可读，不含隐藏测试用例。 */
public record ProblemDetailVO(
    Long id,
    Integer problemNo,
    String title,
    Integer difficulty,
    String type,
    String skillCategory,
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
    List<TemplateVO> templates,
    List<String> hints,
    Long versionId,
    Integer versionNo
) {

    public static ProblemDetailVO of(Problem p, List<TagVO> tags, List<TemplateVO> templates, List<String> hints) {
        return new ProblemDetailVO(p.getId(), p.getProblemNo(), p.getTitle(), p.getDifficulty(), p.getProblemType(),
            p.getSkillCategory(), p.getDescription(), p.getInputDesc(), p.getOutputDesc(), p.getSampleInput(), p.getSampleOutput(),
            p.getTimeComplexity(), p.getSpaceComplexity(), p.getTimeLimitMs(), p.getMemoryLimitMb(),
            p.getCreateTime(), p.getUpdateTime(), tags, templates, hints, p.getPublishedVersionId(), null);
    }

    public static ProblemDetailVO of(ProblemVersion p, Integer problemNo, List<TagVO> tags, List<TemplateVO> templates,
                                     List<String> hints) {
        return new ProblemDetailVO(p.getProblemId(), problemNo, p.getTitle(), p.getDifficulty(), p.getProblemType(),
            p.getSkillCategory(), p.getDescription(), p.getInputDesc(), p.getOutputDesc(), p.getSampleInput(), p.getSampleOutput(),
            p.getTimeComplexity(), p.getSpaceComplexity(), p.getTimeLimitMs(), p.getMemoryLimitMb(),
            p.getCreateTime(), p.getPublishedAt(), tags, templates, hints, p.getId(), p.getVersionNo());
    }
}

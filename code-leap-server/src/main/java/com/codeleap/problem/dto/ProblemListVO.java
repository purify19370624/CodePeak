package com.codeleap.problem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.problem.entity.Problem;
import com.codeleap.problem.version.ProblemVersion;

/** 列表行：不带题面和样例，减少分页响应体积。 */
public record ProblemListVO(
    Long id,
    Integer problemNo,
    String title,
    Integer difficulty,
    String type,
    LocalDateTime createTime,
    List<TagVO> tags,
    Long versionId,
    Integer versionNo
) {

    public static ProblemListVO of(Problem p, List<TagVO> tags) {
        return new ProblemListVO(p.getId(), p.getProblemNo(), p.getTitle(), p.getDifficulty(), p.getProblemType(),
            p.getCreateTime(), tags, p.getPublishedVersionId(), null);
    }

    public static ProblemListVO of(ProblemVersion p, Integer problemNo, List<TagVO> tags) {
        return new ProblemListVO(p.getProblemId(), problemNo, p.getTitle(), p.getDifficulty(), p.getProblemType(),
            p.getPublishedAt() == null ? p.getCreateTime() : p.getPublishedAt(), tags, p.getId(), p.getVersionNo());
    }
}

package com.codeleap.problem.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.codeleap.problem.entity.Problem;

/** 列表行：不带题面和样例，减少分页响应体积。 */
public record ProblemListVO(
    Long id,
    String title,
    Integer difficulty,
    String type,
    LocalDateTime createTime,
    List<TagVO> tags
) {

    public static ProblemListVO of(Problem p, List<TagVO> tags) {
        return new ProblemListVO(p.getId(), p.getTitle(), p.getDifficulty(), p.getProblemType(),
            p.getCreateTime(), tags);
    }
}

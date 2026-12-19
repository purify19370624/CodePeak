package com.codeleap.answer.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 用户针对某道题发布的题解。 */
@Data
@Table("problem_solution_post")
public class ProblemSolutionPost {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private Long userId;
    private String title;
    private String content;
    private String language;
    private String code;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @Column(isLogicDelete = true)
    private Integer deleted;
}

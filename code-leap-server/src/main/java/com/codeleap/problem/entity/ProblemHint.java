package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 题目工作副本中的渐进提示，发布时会快照到题目版本。 */
@Data
@Table("problem_hint")
public class ProblemHint {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private Integer hintNo;
    private String content;
    private LocalDateTime updateTime;
}

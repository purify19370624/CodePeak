package com.codeleap.answer.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 题目参考答案，与 problem 一对一；答案正文不得放入普通题目详情。 */
@Data
@Table("problem_answer")
public class ProblemAnswer {

    @Id
    private Long problemId;
    private String referenceAnswer;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

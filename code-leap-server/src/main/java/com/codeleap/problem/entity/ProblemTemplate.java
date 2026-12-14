package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 problem_template：每种语言一条初始代码，(problem_id, language) 唯一。 */
@Data
@TableName("problem_template")
public class ProblemTemplate {

    @TableId
    private Long id;
    private Long problemId;
    private String language;
    private String code;
    private LocalDateTime updateTime;
}

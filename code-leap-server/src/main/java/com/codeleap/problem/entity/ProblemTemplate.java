package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 problem_template：每种语言一条初始代码，(problem_id, language) 唯一。 */
@Data
@Table("problem_template")
public class ProblemTemplate {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private String language;
    private String code;
    private LocalDateTime updateTime;
}

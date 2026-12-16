package com.codeleap.answer.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 某道题的一种编程语言参考答案。 */
@Data
@Table("problem_reference_solution")
public class ProblemReferenceSolution {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private String language;
    private String code;
    private Integer verified;
    private LocalDateTime updateTime;
}

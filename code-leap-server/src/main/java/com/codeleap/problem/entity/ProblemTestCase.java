package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 problem_test_case：评测用的隐藏用例，只有管理员能读。 */
@Data
@Table("problem_test_case")
public class ProblemTestCase {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private String input;
    private String output;
    private LocalDateTime createTime;
}

package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 problem_test_case：评测用的隐藏用例，只有管理员能读。 */
@Data
@TableName("problem_test_case")
public class ProblemTestCase {

    @TableId
    private Long id;
    private Long problemId;
    private String input;
    private String output;
    private LocalDateTime createTime;
}

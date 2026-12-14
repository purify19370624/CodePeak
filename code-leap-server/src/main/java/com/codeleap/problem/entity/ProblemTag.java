package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 problem_tag：题目与知识点的多对多关联。 */
@Data
@TableName("problem_tag")
public class ProblemTag {

    @TableId
    private Long id;
    private Long problemId;
    private Long tagId;
    private LocalDateTime createTime;
}

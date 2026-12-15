package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 problem_tag：题目与知识点的多对多关联。 */
@Data
@Table("problem_tag")
public class ProblemTag {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private Long tagId;
    private LocalDateTime createTime;
}

package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 problem：difficulty 1 简单 / 2 中等 / 3 困难，problem_type 取 PROGRAMMING / CHOICE / FILL。 */
@Data
@Table("problem")
public class Problem {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Integer problemNo;
    private String title;
    private Integer difficulty;
    private String problemType;
    private String skillCategory;
    private String description;
    private String inputDesc;
    private String outputDesc;
    private String sampleInput;
    private String sampleOutput;
    private String timeComplexity;
    private String spaceComplexity;
    private Integer timeLimitMs;
    private Integer memoryLimitMb;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long publishedVersionId;
    /** 工作副本内容版本；异步发布据此阻止排队后的修改被执行任务意外发布。 */
    private Long contentRevision;
    @Column(isLogicDelete = true)
    private Integer deleted;
}

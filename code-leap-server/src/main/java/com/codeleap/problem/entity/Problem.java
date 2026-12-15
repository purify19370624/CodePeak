package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 problem：difficulty 1 简单 / 2 中等 / 3 困难，problem_type 取 PROGRAMMING / CHOICE / FILL。 */
@Data
@TableName("problem")
public class Problem {

    @TableId
    private Long id;
    private String title;
    private Integer difficulty;
    private String problemType;
    // ALWAYS：PUT 时清空这些字段要真的写回 NULL，而不是被 updateById 跳过
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String inputDesc;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String outputDesc;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sampleInput;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sampleOutput;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String timeComplexity;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String spaceComplexity;
    private Integer timeLimitMs;
    private Integer memoryLimitMb;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer deleted;
}

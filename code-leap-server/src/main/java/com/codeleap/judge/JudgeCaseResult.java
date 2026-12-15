package com.codeleap.judge;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 单个测试点的结果；不保存隐藏输入和期望输出。 */
@Data
@TableName("judge_case_result")
public class JudgeCaseResult {

    @TableId
    private Long id;
    private Long submissionId;
    private Integer caseNo;
    private String status;
    private Integer timeUsedMs;
    private Integer memoryUsedKb;
    private String message;
    private LocalDateTime createTime;
}

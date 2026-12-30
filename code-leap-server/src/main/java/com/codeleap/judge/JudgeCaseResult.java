package com.codeleap.judge;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 单个测试点的结果；答案错误时保存用于展示的实际输出和预期输出。 */
@Data
@Table("judge_case_result")
public class JudgeCaseResult {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long submissionId;
    private Integer caseNo;
    private String status;
    private Integer timeUsedMs;
    private Integer memoryUsedKb;
    private String message;
    private String caseInput;
    private String actualOutput;
    private String expectedOutput;
    private LocalDateTime createTime;
}

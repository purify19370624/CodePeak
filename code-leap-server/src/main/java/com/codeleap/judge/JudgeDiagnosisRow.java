package com.codeleap.judge;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class JudgeDiagnosisRow {
    private Long id;
    private Long userId;
    private Long problemId;
    private Long problemVersionId;
    private String status;
    private LocalDateTime createTime;
    private String diagnosisCategory;
    private Integer diagnosisCaseNo;
}

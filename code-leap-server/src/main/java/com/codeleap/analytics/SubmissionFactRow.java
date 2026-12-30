package com.codeleap.analytics;

import java.time.LocalDateTime;

import lombok.Data;

@Data
public class SubmissionFactRow {
    private Long id;
    private Long problemId;
    private String status;
    private LocalDateTime createTime;
}

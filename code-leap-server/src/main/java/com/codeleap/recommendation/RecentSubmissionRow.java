package com.codeleap.recommendation;

import java.time.LocalDateTime;

import lombok.Data;

/** 难度画像只需要提交结果、题目难度和时间，不读取源代码或判题输出。 */
@Data
public class RecentSubmissionRow {
    private Long id;
    private Long problemId;
    private Integer difficulty;
    private String status;
    private LocalDateTime createTime;
}

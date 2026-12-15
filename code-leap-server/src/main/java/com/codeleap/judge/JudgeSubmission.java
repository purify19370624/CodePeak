package com.codeleap.judge;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 judge_submission：一次提交的判题状态、资源和错误信息。 */
@Data
@TableName("judge_submission")
public class JudgeSubmission {

    @TableId
    private Long id;
    private Long userId;
    private Long problemId;
    private String language;
    private String code;
    private String status;
    private Integer timeUsedMs;
    private Integer memoryUsedKb;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime startedAt;
    private LocalDateTime finishedAt;
    private String leaseOwner;
    private LocalDateTime leaseUntil;
    private Integer attemptCount;
    private LocalDateTime nextAttemptAt;
}

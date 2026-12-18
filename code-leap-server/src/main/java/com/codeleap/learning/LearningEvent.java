package com.codeleap.learning;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 学习动作事件；只记录行为与摘要，不复制源代码。 */
@Data
@Table("learning_event")
public class LearningEvent {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long userId;
    private Long problemId;
    private Long problemVersionId;
    private Long submissionId;
    private String eventType;
    private String detail;
    private LocalDateTime createTime;
}

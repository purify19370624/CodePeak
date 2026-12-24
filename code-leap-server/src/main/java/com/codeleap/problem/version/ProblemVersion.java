package com.codeleap.problem.version;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 不可变题目版本；题库、判题和历史学习记录都通过版本 ID 关联。 */
@Data
@Table("problem_version")
public class ProblemVersion {

    public static final String IN_REVIEW = "IN_REVIEW";
    public static final String CHANGES_REQUESTED = "CHANGES_REQUESTED";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String RETIRED = "RETIRED";

    public static final String VALIDATION_PENDING = "PENDING";
    public static final String VALIDATION_PASSED = "PASSED";
    public static final String VALIDATION_FAILED = "FAILED";
    public static final String VALIDATION_LEGACY = "LEGACY";

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long problemId;
    private Integer versionNo;
    private String status;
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
    private String referenceAnswer;
    private String validationStatus;
    private String validationMessage;
    /** 异步发布明细的唯一键；同一明细重投时复用已有候选快照。 */
    private String operationKey;
    private LocalDateTime createTime;
    private LocalDateTime publishedAt;
}

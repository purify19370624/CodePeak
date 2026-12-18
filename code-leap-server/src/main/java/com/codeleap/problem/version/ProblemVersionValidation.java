package com.codeleap.problem.version;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 发布前某个语言参考解的验题结果。 */
@Data
@Table("problem_version_validation")
public class ProblemVersionValidation {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long versionId;
    private String language;
    private String status;
    private Integer passedCases;
    private Integer totalCases;
    private Integer timeUsedMs;
    private String message;
    private LocalDateTime createTime;
}

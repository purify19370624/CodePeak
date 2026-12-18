package com.codeleap.problem.version;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 某一题目版本的测试点快照。 */
@Data
@Table("problem_version_test_case")
public class ProblemVersionTestCase {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long versionId;
    private Integer caseNo;
    private String input;
    private String output;
}

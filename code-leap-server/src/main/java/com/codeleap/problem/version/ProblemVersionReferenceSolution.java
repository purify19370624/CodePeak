package com.codeleap.problem.version;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

@Data
@Table("problem_version_reference_solution")
public class ProblemVersionReferenceSolution {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private Long versionId;
    private String language;
    private String code;
}

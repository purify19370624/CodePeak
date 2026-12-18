package com.codeleap.judge;

import com.mybatisflex.core.BaseMapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface JudgeSubmissionMapper extends BaseMapper<JudgeSubmission> {

    @Update("""
        UPDATE judge_submission
           SET diagnosis_category = #{category}, diagnosis_case_no = #{caseNo}
         WHERE id = #{submissionId}
        """)
    int updateDiagnosis(@Param("submissionId") Long submissionId,
                        @Param("category") String category,
                        @Param("caseNo") Integer caseNo);
}

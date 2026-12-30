package com.codeleap.judge;

import java.util.List;

import com.mybatisflex.core.BaseMapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface JudgeCaseResultMapper extends BaseMapper<JudgeCaseResult> {

    @Insert("""
        <script>
        INSERT INTO judge_case_result
            (submission_id, case_no, status, time_used_ms, memory_used_kb, message, case_input,
             actual_output, expected_output, create_time)
        VALUES
        <foreach collection='rows' item='row' separator=','>
            (#{row.submissionId}, #{row.caseNo}, #{row.status}, #{row.timeUsedMs},
             #{row.memoryUsedKb}, #{row.message}, #{row.caseInput}, #{row.actualOutput},
             #{row.expectedOutput}, #{row.createTime})
        </foreach>
        </script>
        """)
    int insertRows(@Param("rows") List<JudgeCaseResult> rows);

    @Select("""
        SELECT case_no, status, time_used_ms, memory_used_kb
          FROM judge_case_result WHERE submission_id = #{submissionId}
         ORDER BY case_no LIMIT 200
        """)
    List<JudgeCaseResult> findSafeSummaries(@Param("submissionId") Long submissionId);
}

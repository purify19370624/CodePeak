package com.codeleap.problem.mapper;

import com.mybatisflex.core.BaseMapper;
import com.codeleap.problem.entity.Problem;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProblemMapper extends BaseMapper<Problem> {

    @Select("SELECT COALESCE(MAX(problem_no), 0) + 1 FROM problem")
    int nextProblemNo();
}

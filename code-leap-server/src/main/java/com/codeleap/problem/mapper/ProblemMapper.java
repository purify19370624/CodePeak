package com.codeleap.problem.mapper;

import java.util.List;

import com.mybatisflex.core.BaseMapper;
import com.codeleap.problem.entity.Problem;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ProblemMapper extends BaseMapper<Problem> {

    @Select("SELECT CASE WHEN MAX(problem_no) > 0 THEN MAX(problem_no) + 1 ELSE 1 END FROM problem")
    int nextPublishedProblemNo();

    @Select("SELECT COALESCE(MIN(problem_no), 0) - 1 FROM problem WHERE problem_no < 0")
    int nextDraftProblemNo();

    @Select("SELECT COALESCE(MIN(problem_no), 0) FROM problem WHERE problem_no < 0")
    int minNegativeProblemNo();

    @Select("SELECT COUNT(*) FROM problem WHERE "
        + "(published_version_id IS NULL AND problem_no >= 0) "
        + "OR (deleted <> 0 AND problem_no >= 0) "
        + "OR (deleted = 0 AND published_version_id IS NOT NULL AND problem_no <= 0)")
    int countLegacyProblemNumbers();

    @Select("SELECT id FROM problem WHERE "
        + "(published_version_id IS NULL AND problem_no >= 0) "
        + "OR (deleted <> 0 AND problem_no >= 0) ORDER BY id ASC")
    List<Long> nonPublishedProblemIdsWithNonNegativeNumbers();

    @Select("SELECT id FROM problem WHERE deleted = 0 AND published_version_id IS NOT NULL "
        + "ORDER BY problem_no ASC, id ASC")
    List<Long> publishedProblemIdsForNumbering();

    @Update("UPDATE problem SET problem_no = #{problemNo} WHERE id = #{id}")
    int updateProblemNumber(@Param("id") Long id, @Param("problemNo") int problemNo);

    @Update("<script>UPDATE problem SET problem_no = CASE id "
        + "<foreach collection='assignments' item='item'>WHEN #{item.id} THEN #{item.problemNo} </foreach>"
        + "END WHERE id IN "
        + "<foreach collection='assignments' item='item' open='(' separator=',' close=')'>#{item.id}</foreach>"
        + "</script>")
    int batchUpdateProblemNumbers(@Param("assignments") List<ProblemNumberAssignment> assignments);

    @Update("<script>UPDATE problem SET deleted = 1 WHERE deleted = 0 AND id IN "
        + "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
        + "</script>")
    int logicallyDeleteByIds(@Param("ids") List<Long> ids);

    @Select("SELECT * FROM problem WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Problem selectForUpdate(@Param("id") Long id);

    @Select("SELECT next_value FROM problem_number_sequence "
        + "WHERE sequence_name = 'problem_no' FOR UPDATE")
    Long lockProblemNumberSequence();

    @Update("UPDATE problem_number_sequence SET next_value = next_value + 1 "
        + "WHERE sequence_name = 'problem_no'")
    int incrementProblemNumberSequence();

    @Update("UPDATE problem_number_sequence SET next_value = #{nextValue} "
        + "WHERE sequence_name = 'problem_no'")
    int setProblemNumberSequence(@Param("nextValue") long nextValue);

    @Update("UPDATE problem SET content_revision = COALESCE(content_revision, 0) + 1 "
        + "WHERE id = #{id} AND deleted = 0")
    int incrementContentRevision(@Param("id") Long id);
}

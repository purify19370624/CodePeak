package com.codeleap.diagnosis;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AiDiagnosisPublicDataMapper {
    @Select("SELECT tag_name FROM problem_version_tag WHERE version_id = #{versionId} ORDER BY id")
    List<String> versionTags(@Param("versionId") Long versionId);

    @Select("""
        SELECT k.name FROM problem_tag pt JOIN knowledge_tag k ON k.id = pt.tag_id
         WHERE pt.problem_id = #{problemId} ORDER BY pt.id
        """)
    List<String> problemTags(@Param("problemId") Long problemId);
}

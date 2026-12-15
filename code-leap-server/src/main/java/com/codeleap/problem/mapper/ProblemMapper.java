package com.codeleap.problem.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.codeleap.problem.entity.Problem;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProblemMapper extends BaseMapper<Problem> {

    @Select({
        "<script>",
        "SELECT p.* FROM problem p",
        "WHERE p.deleted = 0",
        "<if test='difficulty != null'>AND p.difficulty = #{difficulty}</if>",
        "<if test='type != null'>AND p.problem_type = #{type}</if>",
        "<if test='keyword != null and fullText'>",
        "  AND MATCH(p.title) AGAINST (#{fullTextQuery} IN BOOLEAN MODE)",
        "</if>",
        "<if test='keyword != null and !fullText'>AND p.title LIKE CONCAT('%', #{keyword}, '%')</if>",
        "<if test='tagId != null'>",
        "  AND EXISTS (SELECT 1 FROM problem_tag pt WHERE pt.problem_id = p.id AND pt.tag_id = #{tagId})",
        "</if>",
        "ORDER BY p.id DESC",
        "</script>"
    })
    Page<Problem> selectFilteredPage(Page<Problem> page,
                                     @Param("difficulty") Integer difficulty,
                                     @Param("tagId") Long tagId,
                                     @Param("type") String type,
                                     @Param("keyword") String keyword,
                                     @Param("fullTextQuery") String fullTextQuery,
                                     @Param("fullText") boolean fullText);
}

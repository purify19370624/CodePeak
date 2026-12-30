package com.codeleap.answer.mapper;

import java.time.LocalDateTime;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProblemSolutionInteractionMapper {

    @Select("SELECT COUNT(*) FROM problem_solution_like WHERE solution_id = #{solutionId}")
    long countLikes(@Param("solutionId") long solutionId);

    @Select("""
        SELECT COUNT(*) FROM problem_solution_like
         WHERE solution_id = #{solutionId} AND user_id = #{userId}
        """)
    long countUserLike(@Param("solutionId") long solutionId, @Param("userId") long userId);

    @Insert("""
        INSERT INTO problem_solution_like (solution_id, user_id, create_time)
        VALUES (#{solutionId}, #{userId}, #{createTime})
        """)
    int insertLike(@Param("solutionId") long solutionId, @Param("userId") long userId,
                   @Param("createTime") LocalDateTime createTime);

    @Delete("DELETE FROM problem_solution_like WHERE solution_id = #{solutionId} AND user_id = #{userId}")
    int deleteLike(@Param("solutionId") long solutionId, @Param("userId") long userId);

    @Select("SELECT COUNT(*) FROM problem_solution_view WHERE solution_id = #{solutionId}")
    long countViews(@Param("solutionId") long solutionId);

    @Insert("""
        INSERT INTO problem_solution_view (solution_id, viewer_user_id, create_time)
        VALUES (#{solutionId}, #{viewerUserId}, #{createTime})
        """)
    int insertView(@Param("solutionId") long solutionId, @Param("viewerUserId") long viewerUserId,
                   @Param("createTime") LocalDateTime createTime);

    @Select("""
        SELECT COUNT(*)
          FROM problem_solution_view view_event
          JOIN problem_solution_post post ON post.id = view_event.solution_id
         WHERE post.user_id = #{authorId}
           AND post.deleted = 0
        """)
    long countAuthorViews(@Param("authorId") long authorId);

    @Select("""
        SELECT COUNT(*)
          FROM problem_solution_view view_event
          JOIN problem_solution_post post ON post.id = view_event.solution_id
         WHERE post.user_id = #{authorId}
           AND post.deleted = 0
           AND view_event.create_time >= #{startTime}
           AND view_event.create_time < #{endTime}
        """)
    long countAuthorViewsBetween(@Param("authorId") long authorId,
                                 @Param("startTime") LocalDateTime startTime,
                                 @Param("endTime") LocalDateTime endTime);

    @Select("""
        SELECT COUNT(*)
          FROM problem_solution_like like_event
          JOIN problem_solution_post post ON post.id = like_event.solution_id
         WHERE post.user_id = #{authorId}
           AND post.deleted = 0
        """)
    long countAuthorLikes(@Param("authorId") long authorId);

    @Select("""
        SELECT COUNT(*)
          FROM problem_solution_like like_event
          JOIN problem_solution_post post ON post.id = like_event.solution_id
         WHERE post.user_id = #{authorId}
           AND post.deleted = 0
           AND like_event.create_time >= #{startTime}
           AND like_event.create_time < #{endTime}
        """)
    long countAuthorLikesBetween(@Param("authorId") long authorId,
                                 @Param("startTime") LocalDateTime startTime,
                                 @Param("endTime") LocalDateTime endTime);
}

package com.codeleap.problem.mapper;

import java.util.List;

import com.codeleap.problem.dto.FavoriteFolderItemRow;
import com.codeleap.problem.dto.FavoriteFolderSummaryRow;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProblemFavoriteMapper {

    @Select("""
        SELECT f.id, f.name
          FROM problem_favorite_folder f
         WHERE f.user_id = #{userId}
         ORDER BY f.create_time, f.id
        """)
    List<FavoriteFolderSummaryRow> selectFolders(@Param("userId") long userId);

    @Select("""
        SELECT fi.folder_id, p.id, p.problem_no, pv.title, pv.difficulty, pv.problem_type AS type
          FROM problem_favorite_item fi
          JOIN problem_favorite_folder f
            ON f.id = fi.folder_id
           AND f.user_id = fi.user_id
          JOIN problem p
            ON p.id = fi.problem_id
           AND p.deleted = 0
          JOIN problem_version pv
            ON pv.id = p.published_version_id
           AND pv.status = 'PUBLISHED'
         WHERE fi.user_id = #{userId}
         ORDER BY fi.create_time DESC, p.id DESC
        """)
    List<FavoriteFolderItemRow> selectFolderItems(@Param("userId") long userId);

    @Select("""
        SELECT id, name
          FROM problem_favorite_folder
         WHERE user_id = #{userId}
           AND name = #{name}
        """)
    FavoriteFolderSummaryRow selectFolderByName(@Param("userId") long userId,
                                                @Param("name") String name);

    @Select("""
        SELECT id, name
          FROM problem_favorite_folder
         WHERE user_id = #{userId}
           AND id = #{folderId}
        """)
    FavoriteFolderSummaryRow selectOwnedFolder(@Param("userId") long userId,
                                               @Param("folderId") long folderId);

    @Select("""
        SELECT COUNT(*)
          FROM problem_favorite_folder
         WHERE id = #{folderId}
           AND user_id = #{userId}
        """)
    int countOwnedFolder(@Param("userId") long userId, @Param("folderId") long folderId);

    @Insert("""
        INSERT IGNORE INTO problem_favorite_folder (user_id, name, create_time, update_time)
        VALUES (#{userId}, #{name}, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
        """)
    int insertFolderIgnore(@Param("userId") long userId, @Param("name") String name);

    @Insert("""
        INSERT IGNORE INTO problem_favorite_item (user_id, folder_id, problem_id, create_time)
        VALUES (#{userId}, #{folderId}, #{problemId}, CURRENT_TIMESTAMP)
        """)
    int insertItemIgnore(@Param("userId") long userId,
                         @Param("folderId") long folderId,
                         @Param("problemId") long problemId);

    @Delete("""
        DELETE FROM problem_favorite_item
         WHERE user_id = #{userId}
           AND folder_id = #{folderId}
           AND problem_id = #{problemId}
        """)
    int deleteFolderItem(@Param("userId") long userId,
                         @Param("folderId") long folderId,
                         @Param("problemId") long problemId);

    @Delete("""
        DELETE FROM problem_favorite_item
         WHERE user_id = #{userId}
           AND problem_id = #{problemId}
        """)
    int deleteProblemEverywhere(@Param("userId") long userId, @Param("problemId") long problemId);

    @Delete("""
        DELETE FROM problem_favorite_item
         WHERE user_id = #{userId}
           AND folder_id = #{folderId}
        """)
    int deleteFolderItems(@Param("userId") long userId, @Param("folderId") long folderId);

    @Delete("""
        DELETE FROM problem_favorite_folder
         WHERE user_id = #{userId}
           AND id = #{folderId}
        """)
    int deleteFolder(@Param("userId") long userId, @Param("folderId") long folderId);

    @Select("""
        SELECT COUNT(*)
          FROM problem p
          JOIN problem_version pv
            ON pv.id = p.published_version_id
           AND pv.status = 'PUBLISHED'
         WHERE p.id = #{problemId}
           AND p.deleted = 0
        """)
    int countPublished(@Param("problemId") long problemId);
}

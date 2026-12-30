package com.codeleap.diagnosis;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AiDiagnosisHistoryMapper {
    List<AiDiagnosisHistoryRow> selectPage(@Param("userId") Long userId,
                                           @Param("startTime") LocalDateTime startTime,
                                           @Param("endTime") LocalDateTime endTime,
                                           @Param("pattern") String pattern,
                                           @Param("size") int size,
                                           @Param("offset") int offset);

    long count(@Param("userId") Long userId,
               @Param("startTime") LocalDateTime startTime,
               @Param("endTime") LocalDateTime endTime,
               @Param("pattern") String pattern);
}

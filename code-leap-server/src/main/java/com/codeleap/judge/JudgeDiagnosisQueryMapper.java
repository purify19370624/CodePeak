package com.codeleap.judge;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface JudgeDiagnosisQueryMapper {

    List<JudgeDiagnosisRow> selectPage(@Param("userId") Long userId,
                                       @Param("failureStatuses") List<String> failureStatuses,
                                       @Param("startTime") LocalDateTime startTime,
                                       @Param("endTime") LocalDateTime endTime,
                                       @Param("matchedStatuses") List<String> matchedStatuses,
                                       @Param("titlePattern") String titlePattern,
                                       @Param("size") int size,
                                       @Param("offset") int offset);

    long count(@Param("userId") Long userId,
               @Param("failureStatuses") List<String> failureStatuses,
               @Param("startTime") LocalDateTime startTime,
               @Param("endTime") LocalDateTime endTime,
               @Param("matchedStatuses") List<String> matchedStatuses,
               @Param("titlePattern") String titlePattern);
}

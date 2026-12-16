package com.codeleap.common;

import java.util.List;
import java.util.function.Function;

import com.mybatisflex.core.paginate.Page;

/** 对外分页结构，保持既有接口的 records/total/size/current/pages 字段。 */
public record PageResult<T>(List<T> records, long total, long size, long current, long pages) {

    public static <S, T> PageResult<T> of(Page<S> page, Function<S, T> mapper) {
        return new PageResult<>(page.getRecords().stream().map(mapper).toList(),
            page.getTotalRow(), page.getPageSize(), page.getPageNumber(), page.getTotalPage());
    }
}

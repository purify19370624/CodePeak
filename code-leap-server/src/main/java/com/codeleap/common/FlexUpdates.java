package com.codeleap.common;

import java.util.function.Consumer;

import com.mybatisflex.core.update.UpdateWrapper;

/** 构造只包含明确赋值字段的 MyBatis-Flex 更新实体，可正确写入 NULL。 */
public final class FlexUpdates {

    private FlexUpdates() {
    }

    public static <T> T entity(Class<T> type, Consumer<UpdateWrapper<T>> changes) {
        UpdateWrapper<T> wrapper = UpdateWrapper.of(type);
        changes.accept(wrapper);
        return wrapper.toEntity();
    }
}

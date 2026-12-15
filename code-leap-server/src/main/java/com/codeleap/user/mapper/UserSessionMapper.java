package com.codeleap.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.codeleap.user.entity.UserSession;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserSessionMapper extends BaseMapper<UserSession> {
}

package com.codeleap.user.mapper;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.codeleap.user.entity.SysUserRole;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {

    @Select("SELECT r.role_code FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id WHERE ur.user_id = #{userId}")
    List<String> selectRoleCodes(@Param("userId") Long userId);

    @Select({
        "<script>",
        "SELECT ur.user_id, r.role_code",
        "FROM sys_user_role ur JOIN sys_role r ON r.id = ur.role_id",
        "WHERE ur.user_id IN",
        "<foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>",
        "ORDER BY ur.user_id, ur.id",
        "</script>"
    })
    List<UserRoleCodeRow> selectRolesByUserIds(@Param("userIds") List<Long> userIds);
}

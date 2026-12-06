package com.carrental.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.carrental.user.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    @Select("SELECT * FROM sys_user WHERE username = #{username} AND deleted = 0 LIMIT 1")
    User findByUsername(@Param("username") String username);

    /** 每次请求校验：账号是否被禁用、令牌版本是否已被吊销 */
    @Select("""
            SELECT id, status, role, token_version AS tokenVersion
              FROM sys_user WHERE id = #{id} AND deleted = 0 LIMIT 1
            """)
    User findAuthState(@Param("id") Long id);
}

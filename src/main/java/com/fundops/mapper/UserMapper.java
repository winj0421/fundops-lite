package com.fundops.mapper;

import com.fundops.entity.UserInfo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface UserMapper {

    @Select("SELECT * FROM user_info WHERE id = #{id}")
    UserInfo selectById(@Param("id") Long id);

    @Select("SELECT * FROM user_info WHERE username = #{username}")
    List<UserInfo> selectByUsername(@Param("username") String username);
}
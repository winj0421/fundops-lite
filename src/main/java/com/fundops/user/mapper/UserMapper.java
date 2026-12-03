package com.fundops.user.mapper;

import com.fundops.user.entity.UserInfo;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface UserMapper {

    @Select("SELECT * FROM user_info WHERE id = #{id}")
    UserInfo selectById(@Param("id") Long id);

    @Select("SELECT * FROM user_info WHERE username = #{username}")
    List<UserInfo> selectByUsername(@Param("username") String username);

    @Select("SELECT * FROM user_info WHERE username = #{username} LIMIT 1")
    UserInfo selectByUsernameForAuth(@Param("username") String username);

    @Update("UPDATE user_info SET password = #{password} WHERE id = #{id}")
    int updatePassword(@Param("id") Long id, @Param("password") String password);

    @Update("UPDATE user_info SET role = #{role} WHERE username = #{username}")
    int updateRole(@Param("username") String username, @Param("role") String role);

    @Insert("INSERT INTO user_info (username, password, real_name, role, status, phone) " +
            "VALUES (#{username}, #{password}, #{realName}, #{role}, #{status}, #{phone})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(UserInfo user);
}

package com.fundops.service;

import com.fundops.common.NotFoundException;
import com.fundops.entity.UserInfo;
import com.fundops.mapper.UserMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class UserService {

    private final UserMapper userMapper;

    public UserService(UserMapper userMapper) {
        this.userMapper = userMapper;
    }

    public UserInfo getUserById(Long id) {
        UserInfo user = userMapper.selectById(id);

        if (user == null) {
            throw new NotFoundException("用户不存在");
        }

        return user;
    }

    public List<UserInfo> getUsersByUsername(String username) {
        return userMapper.selectByUsername(username);
    }
}
package com.fundops.user.service;

import com.fundops.common.NotFoundException;
import com.fundops.common.PageResult;
import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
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

    /**
     * 分页查询用户列表。
     * keyword 为空或 null 时返回全部用户；
     * 否则按用户名 / 真实姓名 / 手机号 模糊匹配。
     */
    public PageResult<UserInfo> pageUsers(String keyword, int page, int size) {
        if (page < 1) page = 1;
        if (size < 1) size = 10;
        if (size > 200) size = 200;
        int offset = (page - 1) * size;

        String trimmed = keyword == null ? "" : keyword.trim();
        long total;
        List<UserInfo> records;
        if (trimmed.isEmpty()) {
            total = userMapper.countAll();
            records = userMapper.selectByPage(offset, size);
        } else {
            total = userMapper.countByKeyword(trimmed);
            records = userMapper.selectByKeyword(trimmed, offset, size);
        }
        int totalPages = (int) Math.ceil((double) total / size);
        return new PageResult<>(page, size, total, totalPages, records);
    }
}

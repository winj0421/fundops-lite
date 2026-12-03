package com.fundops.user.dto;

import lombok.Data;

import java.time.LocalDateTime;

// 用户信息对外视图：不含 password 等认证敏感字段
@Data
public class UserVO {

    private Long id;

    private String username;

    private String realName;

    private String role;

    private Integer status;

    private String phone;

    private LocalDateTime createTime;
}

package com.fundops.user.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UserInfo {

    private Long id;

    private String username;

    private String password;

    private String realName;

    private String role;

    private Integer status;

    private LocalDateTime createTime;

    private String phone;
}

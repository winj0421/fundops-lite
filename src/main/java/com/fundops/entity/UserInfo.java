package com.fundops.entity;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class UserInfo {

    private Long id;

    private String username;

    private String realName;

    private Integer status;

    private LocalDateTime createTime;

    private String phone;
}
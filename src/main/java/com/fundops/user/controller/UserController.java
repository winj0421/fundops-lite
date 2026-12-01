package com.fundops.user.controller;

import com.fundops.common.Result;
import com.fundops.user.entity.UserInfo;
import com.fundops.user.service.UserService;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    // 根据用户ID查询
    @GetMapping("/{id}")
    public Result<UserInfo> getUserById(@PathVariable Long id) {
        UserInfo user = userService.getUserById(id);
        return Result.success(user);
    }

    // 根据用户名查询
    @GetMapping("/search")
    public Result<List<UserInfo>> getUsersByUsername(
            @RequestParam
            @NotBlank(message = "用户名不能为空")
            String username) {
        List<UserInfo> users = userService.getUsersByUsername(username);
        return Result.success(users);
    }
}

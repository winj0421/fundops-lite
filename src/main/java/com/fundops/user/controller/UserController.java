package com.fundops.user.controller;

import com.fundops.common.Result;
import com.fundops.user.dto.UserVO;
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

    // 根据用户ID查询（返回安全视图，不含密码）
    @GetMapping("/{id}")
    public Result<UserVO> getUserById(@PathVariable Long id) {
        UserVO user = toVO(userService.getUserById(id));
        return Result.success(user);
    }

    // 根据用户名查询（返回安全视图，不含密码）
    @GetMapping("/search")
    public Result<List<UserVO>> getUsersByUsername(
            @RequestParam
            @NotBlank(message = "用户名不能为空")
            String username) {
        List<UserVO> users = userService.getUsersByUsername(username)
                .stream()
                .map(UserController::toVO)
                .toList();
        return Result.success(users);
    }

    // 实体 -> 对外视图：只暴露业务需要的字段，password 不会出现在响应中
    private static UserVO toVO(UserInfo user) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setRole(user.getRole());
        vo.setStatus(user.getStatus());
        vo.setPhone(user.getPhone());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }
}

package com.fundops.user.controller;

import com.fundops.common.Result;
import com.fundops.common.PageResult;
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

    // 分页查询用户列表。keyword 为空时返回全部；否则按用户名 / 真实姓名 / 手机号 模糊匹配。
    @GetMapping
    public Result<PageResult<UserVO>> pageUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageResult<UserInfo> raw = userService.pageUsers(keyword, page, size);
        List<UserVO> voList = raw.getRecords().stream().map(UserController::toVO).toList();
        PageResult<UserVO> result = new PageResult<>(
                raw.getPage(), raw.getSize(), raw.getTotal(), raw.getTotalPages(), voList);
        return Result.success(result);
    }

    // 根据用户ID查询（返回安全视图，不含密码）
    @GetMapping("/{id}")
    public Result<UserVO> getUserById(@PathVariable Long id) {
        UserVO user = toVO(userService.getUserById(id));
        return Result.success(user);
    }

    // 根据用户名精确查询（返回安全视图，不含密码）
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

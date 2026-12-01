package com.fundops.user.service;

import com.fundops.security.JwtService;
import com.fundops.user.dto.LoginResponse;
import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

// 认证业务：登录校验 + 签发 token
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(String username, String rawPassword) {
        UserInfo user = userMapper.selectByUsernameForAuth(username);

        // 用户不存在
        if (user == null) {
            throw new BadCredentialsException("用户名或密码错误");
        }

        // 密码不匹配
        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            throw new BadCredentialsException("用户名或密码错误");
        }

        // 用户已停用（密码对但账号被停用）
        if (user.getStatus() != 1) {
            throw new DisabledException("账号已停用");
        }

        String token = jwtService.generateToken(user.getUsername(), user.getRole());
        return new LoginResponse(token, 86400, user.getUsername(), user.getRole());
    }
}

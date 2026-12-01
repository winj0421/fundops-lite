package com.fundops.user.controller;

import com.fundops.common.Result;
import com.fundops.user.dto.LoginRequest;
import com.fundops.user.dto.LoginResponse;
import com.fundops.user.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 认证接口
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ResponseEntity<Result<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        try {
            LoginResponse response = authService.login(request.getUsername(), request.getPassword());
            return ResponseEntity.ok(Result.success(response));
        } catch (BadCredentialsException e) {
            // 密码错误 → 401 Unauthorized（认证失败，语义比 400 更准确）
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Result.error(401, e.getMessage()));
        } catch (DisabledException e) {
            // 账号停用 → 403 Forbidden（已认证但被禁用）
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Result.error(403, e.getMessage()));
        }
    }
}

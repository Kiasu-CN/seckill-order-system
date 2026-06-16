package com.kiasu.seckillordersystem.controller;

import com.kiasu.seckillordersystem.annotation.OperationLog;
import com.kiasu.seckillordersystem.common.ApiResponse;
import com.kiasu.seckillordersystem.dto.LoginRequest;
import com.kiasu.seckillordersystem.service.AuthService;
import com.kiasu.seckillordersystem.vo.LoginVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * 用户登录。
     *
     * @param request 登录请求
     * @return 登录结果
     */
    @OperationLog("用户登录")
    @PostMapping("/login")
    public ApiResponse<LoginVO> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success(authService.login(request));
    }
}

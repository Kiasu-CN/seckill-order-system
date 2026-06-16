package com.kiasu.seckillordersystem.service;

import com.kiasu.seckillordersystem.common.ErrorCode;
import com.kiasu.seckillordersystem.dto.LoginRequest;
import com.kiasu.seckillordersystem.entity.User;
import com.kiasu.seckillordersystem.exception.BusinessException;
import com.kiasu.seckillordersystem.mapper.UserMapper;
import com.kiasu.seckillordersystem.vo.LoginVO;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private static final int USER_STATUS_ENABLED = 1;

    private final UserMapper userMapper;

    private final TokenService tokenService;

    public AuthService(UserMapper userMapper, TokenService tokenService) {
        this.userMapper = userMapper;
        this.tokenService = tokenService;
    }

    /**
     * 用户登录。
     *
     * @param request 登录请求
     * @return 登录结果
     */
    public LoginVO login(LoginRequest request) {
        // 后续应更改为 BCrypt 等方式保存密码哈希。
        User user = userMapper.selectByUsername(request.getUsername());
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED.getCode(), "用户名或密码错误");
        }
        if (!request.getPassword().equals(user.getPassword())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED.getCode(), "用户名或密码错误");
        }
        if (!Integer.valueOf(USER_STATUS_ENABLED).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN.getCode(), "用户已被禁用");
        }

        String token = tokenService.createToken(user.getId());

        LoginVO loginVO = new LoginVO();
        loginVO.setUserId(user.getId());
        loginVO.setUsername(user.getUsername());
        loginVO.setToken(token);
        return loginVO;
    }
}

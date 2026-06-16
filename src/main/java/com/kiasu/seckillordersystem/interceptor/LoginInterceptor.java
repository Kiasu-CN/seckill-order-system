package com.kiasu.seckillordersystem.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kiasu.seckillordersystem.common.ApiResponse;
import com.kiasu.seckillordersystem.common.ErrorCode;
import com.kiasu.seckillordersystem.common.UserContext;
import com.kiasu.seckillordersystem.service.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class LoginInterceptor implements HandlerInterceptor {

    private final TokenService tokenService;

    private final ObjectMapper objectMapper;

    public LoginInterceptor(TokenService tokenService, ObjectMapper objectMapper) {
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
    }

    /**
     * 登录校验拦截逻辑。
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  处理器
     * @return 是否放行请求
     */
    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) throws Exception {
        // 读取 Authorization，校验 Token，写入 UserContext，失败时返回 401。
        String token = request.getHeader("Authorization");
        if (token == null || token.isBlank()) {
            writeUnauthorizedResponse(response, "用户未登录");
            return false;
        }

        Long userId = tokenService.getUserId(token);
        if (userId == null) {
            writeUnauthorizedResponse(response, "登录状态无效或已过期");
            return false;
        }

        UserContext.setUserId(userId);
        return true;
    }

    /**
     * 请求结束后清理当前线程中的用户信息。
     *
     * @param request  HTTP 请求
     * @param response HTTP 响应
     * @param handler  处理器
     * @param ex       请求异常
     */
    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler,
                                Exception ex) {
        UserContext.clear();
    }

    /**
     * 写入未登录的统一 JSON 响应。
     *
     * @param response HTTP 响应
     * @param message  错误提示
     */
    private void writeUnauthorizedResponse(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        ApiResponse<Void> apiResponse = ApiResponse.fail(ErrorCode.UNAUTHORIZED.getCode(), message);
        response.getWriter().write(objectMapper.writeValueAsString(apiResponse));
    }
}

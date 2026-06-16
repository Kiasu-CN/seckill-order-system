package com.kiasu.seckillordersystem.config;

import com.kiasu.seckillordersystem.interceptor.LoginInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final LoginInterceptor loginInterceptor;

    public WebMvcConfig(LoginInterceptor loginInterceptor) {
        this.loginInterceptor = loginInterceptor;
    }

    /**
     * 注册登录拦截器。
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginInterceptor)
                // 订单相关接口需要登录后访问。
                .addPathPatterns("/api/orders/**", "/api/seckill/**")
                // 登录、健康检查和商品查询保持公开访问。
                .excludePathPatterns("/api/auth/login", "/api/health", "/api/products/**");
    }
}

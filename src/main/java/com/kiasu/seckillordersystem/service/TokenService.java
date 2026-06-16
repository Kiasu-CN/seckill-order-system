package com.kiasu.seckillordersystem.service;

import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TokenService {

    // Demo 阶段使用内存保存 Token，后续接入 Redis 后再替换为 Redis 存储。
    private final Map<String, Long> tokenUserMap = new ConcurrentHashMap<>();

    /**
     * 为用户生成登录 Token。
     *
     * @param userId 用户ID
     * @return 登录 Token
     */
    public String createToken(Long userId) {
        String token = UUID.randomUUID().toString();
        tokenUserMap.put(token, userId);
        return token;
    }

    /**
     * 根据 Token 获取用户ID。
     *
     * @param token 登录 Token
     * @return 用户ID；Token 不存在时返回 null
     */
    public Long getUserId(String token) {
        return tokenUserMap.get(token);
    }
}

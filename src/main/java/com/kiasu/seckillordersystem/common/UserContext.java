package com.kiasu.seckillordersystem.common;

public class UserContext {

    // 使用 ThreadLocal 保存当前请求的用户ID，避免在方法参数中层层传递用户信息。
    private static final ThreadLocal<Long> USER_ID_HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    /**
     * 保存当前请求的用户ID。
     *
     * @param userId 用户ID
     */
    public static void setUserId(Long userId) {
        USER_ID_HOLDER.set(userId);
    }

    /**
     * 获取当前请求的用户ID。
     *
     * @return 用户ID
     */
    public static Long getUserId() {
        return USER_ID_HOLDER.get();
    }

    /**
     * 清理当前请求的用户ID。
     */
    public static void clear() {
        USER_ID_HOLDER.remove();
    }
}

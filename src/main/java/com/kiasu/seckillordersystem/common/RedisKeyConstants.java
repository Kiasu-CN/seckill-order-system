package com.kiasu.seckillordersystem.common;

/**
 * Redis Key 常量。
 */
public class RedisKeyConstants {

    private RedisKeyConstants() {
    }

    public static final String PRODUCT_DETAIL_KEY_PREFIX = "product:detail:";

    public static final String ORDER_REPEAT_KEY_PREFIX = "order:repeat:";

    public static final String PRODUCT_LOCK_KEY_PREFIX = "lock:product:";

    public static final String SECKILL_STOCK_KEY_PREFIX = "seckill:stock:";

    public static final String SECKILL_REPEAT_KEY_PREFIX = "seckill:repeat:";

    public static final String SECKILL_MESSAGE_KEY_PREFIX = "seckill:message:";
}

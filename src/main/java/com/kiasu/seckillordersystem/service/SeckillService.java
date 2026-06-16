package com.kiasu.seckillordersystem.service;

import com.kiasu.seckillordersystem.common.ErrorCode;
import com.kiasu.seckillordersystem.common.RedisKeyConstants;
import com.kiasu.seckillordersystem.common.RocketMqConstants;
import com.kiasu.seckillordersystem.common.UserContext;
import com.kiasu.seckillordersystem.dto.SeckillOrderRequest;
import com.kiasu.seckillordersystem.exception.BusinessException;
import com.kiasu.seckillordersystem.mq.SeckillOrderMessage;
import com.kiasu.seckillordersystem.vo.SeckillOrderVO;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 秒杀服务。
 */
@Service
public class SeckillService {

    private static final long SECKILL_REPEAT_TTL_DAYS = 1;

    private final StringRedisTemplate stringRedisTemplate;

    private final RocketMQTemplate rocketMQTemplate;

    public SeckillService(StringRedisTemplate stringRedisTemplate, RocketMQTemplate rocketMQTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.rocketMQTemplate = rocketMQTemplate;
    }

    /**
     * 提交秒杀请求。
     *
     * <p>请求线程只做 Redis 预扣库存和发送 MQ 消息，不直接创建订单。</p>
     *
     * @param request 秒杀请求
     * @return 秒杀受理结果
     */
    public SeckillOrderVO submitSeckillOrder(SeckillOrderRequest request) {
        Long userId = UserContext.getUserId();
        Long productId = request.getProductId();
        Integer quantity = request.getQuantity();

        String repeatKey = buildRepeatKey(userId, productId);
        Boolean marked = stringRedisTemplate.opsForValue()
                .setIfAbsent(repeatKey, "1", SECKILL_REPEAT_TTL_DAYS, TimeUnit.DAYS);
        if (!Boolean.TRUE.equals(marked)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "请勿重复参与秒杀");
        }

        boolean stockDeducted = false;
        try {
            deductRedisStock(productId, quantity);
            stockDeducted = true;

            SeckillOrderMessage message = buildMessage(userId, productId, quantity);
            rocketMQTemplate.convertAndSend(RocketMqConstants.SECKILL_ORDER_TOPIC, message);

            SeckillOrderVO seckillOrderVO = new SeckillOrderVO();
            seckillOrderVO.setRequestId(message.getRequestId());
            seckillOrderVO.setStatus("PROCESSING");
            return seckillOrderVO;
        } catch (RuntimeException exception) {
            stringRedisTemplate.delete(repeatKey);
            if (stockDeducted) {
                rollbackRedisStock(productId, quantity);
            }
            throw exception;
        }
    }

    /**
     * Redis 预扣库存。
     *
     * @param productId 商品ID
     * @param quantity  购买数量
     */
    private void deductRedisStock(Long productId, Integer quantity) {
        String stockKey = RedisKeyConstants.SECKILL_STOCK_KEY_PREFIX + productId;
        Boolean hasStockKey = stringRedisTemplate.hasKey(stockKey);
        if (!Boolean.TRUE.equals(hasStockKey)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "秒杀库存未初始化");
        }

        Long stock = stringRedisTemplate.opsForValue().decrement(stockKey, quantity);
        if (stock < 0) {
            stringRedisTemplate.opsForValue().increment(stockKey, quantity);
            throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "秒杀库存不足");
        }
    }

    /**
     * 回滚 Redis 预扣库存。
     *
     * @param productId 商品ID
     * @param quantity  购买数量
     */
    private void rollbackRedisStock(Long productId, Integer quantity) {
        String stockKey = RedisKeyConstants.SECKILL_STOCK_KEY_PREFIX + productId;
        stringRedisTemplate.opsForValue().increment(stockKey, quantity);
    }

    /**
     * 构造秒杀订单消息。
     *
     * @param userId    用户ID
     * @param productId 商品ID
     * @param quantity  购买数量
     * @return 秒杀订单消息
     */
    private SeckillOrderMessage buildMessage(Long userId, Long productId, Integer quantity) {
        SeckillOrderMessage message = new SeckillOrderMessage();
        message.setRequestId(UUID.randomUUID().toString());
        message.setUserId(userId);
        message.setProductId(productId);
        message.setQuantity(quantity);
        return message;
    }

    /**
     * 构造秒杀防重复 key。
     *
     * @param userId    用户ID
     * @param productId 商品ID
     * @return 防重复 key
     */
    private String buildRepeatKey(Long userId, Long productId) {
        return RedisKeyConstants.SECKILL_REPEAT_KEY_PREFIX + userId + ":" + productId;
    }
}

package com.kiasu.seckillordersystem.mq;

import com.kiasu.seckillordersystem.common.RocketMqConstants;
import com.kiasu.seckillordersystem.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 秒杀订单消费者。
 */
@Slf4j
@Component
@RocketMQMessageListener(
        topic = RocketMqConstants.SECKILL_ORDER_TOPIC,
        consumerGroup = RocketMqConstants.SECKILL_ORDER_CONSUMER_GROUP
)
public class SeckillOrderConsumer implements RocketMQListener<SeckillOrderMessage> {

    private final OrderService orderService;

    public SeckillOrderConsumer(OrderService orderService) {
        this.orderService = orderService;
    }

    /**
     * 消费秒杀订单消息并异步创建订单。
     *
     * @param message 秒杀订单消息
     */
    @Override
    public void onMessage(SeckillOrderMessage message) {
        log.info("收到秒杀订单消息，requestId={}, userId={}, productId={}, quantity={}",
                message.getRequestId(),
                message.getUserId(),
                message.getProductId(),
                message.getQuantity());
        orderService.createOrderFromSeckillMessage(message);
    }
}

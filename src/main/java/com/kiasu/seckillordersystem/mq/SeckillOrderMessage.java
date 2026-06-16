package com.kiasu.seckillordersystem.mq;

import lombok.Data;

@Data
public class SeckillOrderMessage {

    private String requestId;

    private Long userId;

    private Long productId;

    private Integer quantity;
}

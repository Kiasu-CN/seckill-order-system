package com.kiasu.seckillordersystem.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class OrderCreateVO {

    private Long orderId;

    private String orderNo;

    private BigDecimal totalAmount;

    private Integer status;
}

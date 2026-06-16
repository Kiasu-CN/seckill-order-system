package com.kiasu.seckillordersystem.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Data
public class CreateOrderRequest {

    @Valid
    @NotEmpty(message = "订单商品不能为空")
    private List<CreateOrderItemRequest> items;
}

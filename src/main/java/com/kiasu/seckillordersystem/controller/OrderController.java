package com.kiasu.seckillordersystem.controller;

import com.kiasu.seckillordersystem.annotation.OperationLog;
import com.kiasu.seckillordersystem.common.ApiResponse;
import com.kiasu.seckillordersystem.dto.CreateOrderRequest;
import com.kiasu.seckillordersystem.service.OrderService;
import com.kiasu.seckillordersystem.vo.OrderCreateVO;
import com.kiasu.seckillordersystem.vo.OrderDetailVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @OperationLog("创建订单")
    @PostMapping("/create")
    public ApiResponse<OrderCreateVO> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return ApiResponse.success(orderService.createOrder(request));
    }

    @OperationLog("查询订单详情")
    @GetMapping("/{orderId}")
    public ApiResponse<OrderDetailVO> getOrderDetail(@PathVariable Long orderId) {
        return ApiResponse.success(orderService.getOrderDetail(orderId));
    }

    @OperationLog("查询用户订单列表")
    @GetMapping("/users/{userId}")
    public ApiResponse<List<OrderDetailVO>> listUserOrders(@PathVariable Long userId) {
        return ApiResponse.success(orderService.listUserOrders(userId));
    }
}

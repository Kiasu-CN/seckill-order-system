package com.kiasu.seckillordersystem.controller;

import com.kiasu.seckillordersystem.annotation.OperationLog;
import com.kiasu.seckillordersystem.common.ApiResponse;
import com.kiasu.seckillordersystem.dto.SeckillOrderRequest;
import com.kiasu.seckillordersystem.service.SeckillService;
import com.kiasu.seckillordersystem.vo.SeckillOrderVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 秒杀接口。
 */
@RestController
@RequestMapping("/api/seckill")
public class SeckillController {

    private final SeckillService seckillService;

    public SeckillController(SeckillService seckillService) {
        this.seckillService = seckillService;
    }

    /**
     * 提交秒杀订单。
     *
     * @param request 秒杀请求
     * @return 秒杀受理结果
     */
    @OperationLog("提交秒杀订单")
    @PostMapping("/orders")
    public ApiResponse<SeckillOrderVO> submitSeckillOrder(@Valid @RequestBody SeckillOrderRequest request) {
        return ApiResponse.success(seckillService.submitSeckillOrder(request));
    }
}

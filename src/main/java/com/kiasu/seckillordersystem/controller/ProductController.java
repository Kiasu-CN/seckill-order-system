package com.kiasu.seckillordersystem.controller;

import com.kiasu.seckillordersystem.annotation.OperationLog;
import com.kiasu.seckillordersystem.common.ApiResponse;
import com.kiasu.seckillordersystem.service.ProductService;
import com.kiasu.seckillordersystem.vo.ProductVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @OperationLog("查询商品列表")
    @GetMapping
    public ApiResponse<List<ProductVO>> listProducts() {
        return ApiResponse.success(productService.listAvailableProducts());
    }

    @OperationLog("查询商品详情")
    @GetMapping("/{id}")
    public ApiResponse<ProductVO> getProductDetail(@PathVariable Long id) {
        return ApiResponse.success(productService.getProductDetail(id));
    }
}

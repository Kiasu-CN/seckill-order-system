package com.kiasu.seckillordersystem.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductVO {

    private Long id;

    private String name;

    private String description;

    private BigDecimal price;

    private Integer stock;
}

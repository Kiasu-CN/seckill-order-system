package com.kiasu.seckillordersystem.mapper;

import com.kiasu.seckillordersystem.entity.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ProductMapper {

    List<Product> selectAvailableList();

    Product selectById(@Param("id") Long id);

    int deductStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);
}

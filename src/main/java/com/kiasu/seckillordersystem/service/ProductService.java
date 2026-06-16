package com.kiasu.seckillordersystem.service;

import com.kiasu.seckillordersystem.common.ErrorCode;
import com.kiasu.seckillordersystem.common.RedisKeyConstants;
import com.kiasu.seckillordersystem.entity.Product;
import com.kiasu.seckillordersystem.exception.BusinessException;
import com.kiasu.seckillordersystem.mapper.ProductMapper;
import com.kiasu.seckillordersystem.vo.ProductVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class ProductService {

    private static final int PRODUCT_STATUS_ON_SALE = 1;

    private static final long PRODUCT_DETAIL_CACHE_TTL_MINUTES = 10;

    private final ProductMapper productMapper;

    private final RedisTemplate<String, Object> redisTemplate;

    public ProductService(ProductMapper productMapper, RedisTemplate<String, Object> redisTemplate) {
        this.productMapper = productMapper;
        this.redisTemplate = redisTemplate;
    }

    /**
     * 查询上架商品列表。
     *
     * @return 商品列表
     */
    public List<ProductVO> listAvailableProducts() {
        return productMapper.selectAvailableList()
                .stream()
                .map(this::toVO)
                .toList();
    }

    /**
     * 查询商品详情。
     *
     * 优先查询 Redis 缓存，缓存未命中时再查询 MySQL，并将结果写入 Redis。
     *
     * @param id 商品ID
     * @return 商品详情
     */
    public ProductVO getProductDetail(Long id) {
        String cacheKey = RedisKeyConstants.PRODUCT_DETAIL_KEY_PREFIX + id;

        // 先查 Redis，命中缓存时直接返回，减少数据库访问。
        ProductVO cachedProduct = (ProductVO) redisTemplate.opsForValue().get(cacheKey);
        if (cachedProduct != null) {
            log.info("商品详情缓存命中，productId={}", id);
            return cachedProduct;
        }

        // 缓存未命中时查询 MySQL。
        log.info("商品详情缓存未命中，查询数据库，productId={}", id);
        Product product = productMapper.selectById(id);
        if (product == null || !Integer.valueOf(PRODUCT_STATUS_ON_SALE).equals(product.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND.getCode(), "商品不存在或已下架");
        }

        ProductVO productVO = toVO(product);

        // 写入 Redis 并设置过期时间，避免缓存长期不更新。
        redisTemplate.opsForValue().set(
                cacheKey,
                productVO,
                PRODUCT_DETAIL_CACHE_TTL_MINUTES,
                TimeUnit.MINUTES
        );
        return productVO;
    }

    /**
     * 将商品实体转换为商品返回对象。
     *
     * @param product 商品实体
     * @return 商品返回对象
     */
    private ProductVO toVO(Product product) {
        ProductVO productVO = new ProductVO();
        productVO.setId(product.getId());
        productVO.setName(product.getName());
        productVO.setDescription(product.getDescription());
        productVO.setPrice(product.getPrice());
        productVO.setStock(product.getStock());
        return productVO;
    }
}

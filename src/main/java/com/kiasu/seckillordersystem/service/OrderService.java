package com.kiasu.seckillordersystem.service;

import com.kiasu.seckillordersystem.common.ErrorCode;
import com.kiasu.seckillordersystem.common.RedisKeyConstants;
import com.kiasu.seckillordersystem.common.UserContext;
import com.kiasu.seckillordersystem.dto.CreateOrderItemRequest;
import com.kiasu.seckillordersystem.dto.CreateOrderRequest;
import com.kiasu.seckillordersystem.entity.Order;
import com.kiasu.seckillordersystem.entity.OrderItem;
import com.kiasu.seckillordersystem.entity.Product;
import com.kiasu.seckillordersystem.exception.BusinessException;
import com.kiasu.seckillordersystem.mapper.OrderItemMapper;
import com.kiasu.seckillordersystem.mapper.OrderMapper;
import com.kiasu.seckillordersystem.mapper.ProductMapper;
import com.kiasu.seckillordersystem.mq.SeckillOrderMessage;
import com.kiasu.seckillordersystem.vo.OrderCreateVO;
import com.kiasu.seckillordersystem.vo.OrderDetailVO;
import com.kiasu.seckillordersystem.vo.OrderItemVO;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@Service
public class OrderService {

    private static final int PRODUCT_STATUS_ON_SALE = 1;

    private static final int ORDER_STATUS_CREATED = 0;

    private static final long PRODUCT_LOCK_TTL_SECONDS = 10;

    private static final long REPEAT_ORDER_TTL_DAYS = 30;

    private static final long SECKILL_MESSAGE_TTL_DAYS = 1;

    private final ProductMapper productMapper;

    private final OrderMapper orderMapper;

    private final OrderItemMapper orderItemMapper;

    private final RedisTemplate<String, Object> redisTemplate;

    private final StringRedisTemplate stringRedisTemplate;

    public OrderService(ProductMapper productMapper,
                        OrderMapper orderMapper,
                        OrderItemMapper orderItemMapper,
                        RedisTemplate<String, Object> redisTemplate,
                        StringRedisTemplate stringRedisTemplate) {
        this.productMapper = productMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.redisTemplate = redisTemplate;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 创建普通订单。
     *
     * @param request 创建订单请求，包含订单商品列表
     * @return 订单创建结果
     */
    @Transactional
    public OrderCreateVO createOrder(CreateOrderRequest request) {
        Long userId = UserContext.getUserId();
        List<CreateOrderItemRequest> itemList = request.getItems();
        // 当前下单接口不做购物车合并，同一个订单中重复提交商品直接拒绝。
        checkDuplicateProduct(itemList);

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<OrderItem> orderItems = new ArrayList<>();

        // 先完成商品校验和金额计算，避免在参数明显非法时提前写库。
        for (CreateOrderItemRequest item : itemList) {
            Product product = getAvailableProduct(item.getProductId(), item.getQuantity());
            BigDecimal subtotal = product.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));

            totalAmount = totalAmount.add(subtotal);
            orderItems.add(buildOrderItem(product, item.getQuantity(), subtotal));
        }

        Map<String, String> lockValues = new LinkedHashMap<>();
        List<String> repeatOrderKeys = new ArrayList<>();
        try {
            acquireProductLocks(orderItems, lockValues);
            markRepeatOrder(userId, orderItems, repeatOrderKeys);

            // 使用带 stock >= quantity 条件的 UPDATE 扣库存，作为并发场景下防止超卖的最终保障。
            for (OrderItem orderItem : orderItems) {
                int rows = productMapper.deductStock(orderItem.getProductId(), orderItem.getQuantity());
                if (rows == 0) {
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "商品库存不足");
                }

                // 库存发生变化后删除商品详情缓存，下一次查询会回源 MySQL 获取最新库存。
                deleteProductDetailCache(orderItem.getProductId());
            }

            // 库存全部扣减成功后，再创建订单主表和明细表；任一步失败都会被事务回滚。
            Order order = buildOrder(userId, totalAmount);
            int orderRows = orderMapper.insert(order);
            if (orderRows == 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "创建订单失败");
            }

            for (OrderItem orderItem : orderItems) {
                orderItem.setOrderId(order.getId());
                int itemRows = orderItemMapper.insert(orderItem);
                if (itemRows == 0) {
                    throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "创建订单明细失败");
                }
            }

            return toOrderCreateVO(order);
        } catch (RuntimeException exception) {
            deleteRepeatOrderMarks(repeatOrderKeys);
            throw exception;
        } finally {
            releaseProductLocks(lockValues);
        }
    }

    /**
     * 根据秒杀消息异步创建订单。
     *
     * <p>该方法由 RocketMQ 消费者调用，不依赖 UserContext。</p>
     *
     * @param message 秒杀订单消息
     */
    @Transactional
    public void createOrderFromSeckillMessage(SeckillOrderMessage message) {
        String messageKey = RedisKeyConstants.SECKILL_MESSAGE_KEY_PREFIX + message.getRequestId();
        Boolean marked = stringRedisTemplate.opsForValue()
                .setIfAbsent(messageKey, "1", SECKILL_MESSAGE_TTL_DAYS, TimeUnit.DAYS);
        if (!Boolean.TRUE.equals(marked)) {
            return;
        }

        try {
            Product product = getAvailableProduct(message.getProductId(), message.getQuantity());
            BigDecimal subtotal = product.getPrice().multiply(BigDecimal.valueOf(message.getQuantity()));

            int rows = productMapper.deductStock(message.getProductId(), message.getQuantity());
            if (rows == 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "商品库存不足");
            }
            deleteProductDetailCache(message.getProductId());

            Order order = buildOrder(message.getUserId(), subtotal);
            int orderRows = orderMapper.insert(order);
            if (orderRows == 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "创建订单失败");
            }

            OrderItem orderItem = buildOrderItem(product, message.getQuantity(), subtotal);
            orderItem.setOrderId(order.getId());
            int itemRows = orderItemMapper.insert(orderItem);
            if (itemRows == 0) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "创建订单明细失败");
            }
        } catch (RuntimeException exception) {
            stringRedisTemplate.delete(messageKey);
            rollbackSeckillRedisState(message);
            throw exception;
        }
    }

    /**
     * 消费秒杀消息失败时，回滚 Redis 中的秒杀库存和防重复标记。
     *
     * @param message 秒杀订单消息
     */
    private void rollbackSeckillRedisState(SeckillOrderMessage message) {
        String stockKey = RedisKeyConstants.SECKILL_STOCK_KEY_PREFIX + message.getProductId();
        stringRedisTemplate.opsForValue().increment(stockKey, message.getQuantity());

        String repeatKey = RedisKeyConstants.SECKILL_REPEAT_KEY_PREFIX
                + message.getUserId()
                + ":"
                + message.getProductId();
        stringRedisTemplate.delete(repeatKey);
    }

    /**
     * 校验同一个订单中是否重复提交了同一商品。
     *
     * @param itemList 订单商品列表
     */
    private void checkDuplicateProduct(List<CreateOrderItemRequest> itemList) {
        Set<Long> productIds = new HashSet<>();
        for (CreateOrderItemRequest item : itemList) {
            if (!productIds.add(item.getProductId())) {
                throw new BusinessException(ErrorCode.PARAM_ERROR.getCode(), "订单中不能重复提交同一商品");
            }
        }
    }

    /**
     * 查询并校验可购买商品。
     *
     * @param productId 商品ID
     * @param quantity  购买数量
     * @return 可购买的商品信息
     */
    private Product getAvailableProduct(Long productId, Integer quantity) {
        // 商品存在、上架、库存充足是创建订单前必须满足的业务前置条件。
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND.getCode(), "商品不存在");
        }
        if (!Integer.valueOf(PRODUCT_STATUS_ON_SALE).equals(product.getStatus())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "商品已下架");
        }
        if (product.getStock() < quantity) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "商品库存不足");
        }
        return product;
    }

    /**
     * 根据商品和购买数量构造订单明细对象。
     *
     * @param product  商品信息
     * @param quantity 购买数量
     * @param subtotal 明细小计金额
     * @return 订单明细对象
     */
    private OrderItem buildOrderItem(Product product, Integer quantity, BigDecimal subtotal) {
        OrderItem orderItem = new OrderItem();
        orderItem.setProductId(product.getId());
        orderItem.setProductName(product.getName());
        orderItem.setUnitPrice(product.getPrice());
        orderItem.setQuantity(quantity);
        orderItem.setSubtotal(subtotal);
        return orderItem;
    }

    /**
     * 获取商品维度的 Redis 分布式锁。
     *
     * @param orderItems 订单明细列表
     * @param lockValues 已获取到的锁 key 和锁 value
     */
    private void acquireProductLocks(List<OrderItem> orderItems, Map<String, String> lockValues) {
        List<Long> productIds = orderItems.stream()
                .map(OrderItem::getProductId)
                .sorted()
                .toList();

        for (Long productId : productIds) {
            String lockKey = RedisKeyConstants.PRODUCT_LOCK_KEY_PREFIX + productId;
            String lockValue = generateLockValue();
            Boolean locked = stringRedisTemplate.opsForValue()
                    .setIfAbsent(lockKey, lockValue, PRODUCT_LOCK_TTL_SECONDS, TimeUnit.SECONDS);
            if (!Boolean.TRUE.equals(locked)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "商品正在被抢购，请稍后再试");
            }
            lockValues.put(lockKey, lockValue);
        }
    }

    /**
     * 标记用户已经购买过对应商品，防止重复下单。
     *
     * @param userId          用户ID
     * @param orderItems      订单明细列表
     * @param repeatOrderKeys 本次成功写入的防重复 key
     */
    private void markRepeatOrder(Long userId, List<OrderItem> orderItems, List<String> repeatOrderKeys) {
        for (OrderItem orderItem : orderItems) {
            String repeatKey = buildRepeatOrderKey(userId, orderItem.getProductId());
            Boolean marked = stringRedisTemplate.opsForValue()
                    .setIfAbsent(repeatKey, "1", REPEAT_ORDER_TTL_DAYS, TimeUnit.DAYS);
            if (!Boolean.TRUE.equals(marked)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR.getCode(), "请勿重复下单同一商品");
            }
            repeatOrderKeys.add(repeatKey);
        }
    }

    /**
     * 删除本次事务中已经写入的防重复下单标记。
     *
     * @param repeatOrderKeys 防重复 key 列表
     */
    private void deleteRepeatOrderMarks(List<String> repeatOrderKeys) {
        if (!repeatOrderKeys.isEmpty()) {
            stringRedisTemplate.delete(repeatOrderKeys);
        }
    }

    /**
     * 释放商品分布式锁。
     *
     * @param lockValues 锁 key 和锁 value
     */
    private void releaseProductLocks(Map<String, String> lockValues) {
        for (Map.Entry<String, String> entry : lockValues.entrySet()) {
            unlock(entry.getKey(), entry.getValue());
        }
    }

    /**
     * 使用 Lua 脚本释放锁，避免误删其他请求持有的锁。
     *
     * @param lockKey   锁 key
     * @param lockValue 锁 value
     */
    private void unlock(String lockKey, String lockValue) {
        DefaultRedisScript<Long> redisScript = new DefaultRedisScript<>();
        redisScript.setScriptText("""
                if redis.call('get', KEYS[1]) == ARGV[1] then
                    return redis.call('del', KEYS[1])
                else
                    return 0
                end
                """);
        redisScript.setResultType(Long.class);
        stringRedisTemplate.execute(redisScript, Collections.singletonList(lockKey), lockValue);
    }

    /**
     * 删除商品详情缓存。
     *
     * @param productId 商品ID
     */
    private void deleteProductDetailCache(Long productId) {
        String cacheKey = RedisKeyConstants.PRODUCT_DETAIL_KEY_PREFIX + productId;
        redisTemplate.delete(cacheKey);
    }

    /**
     * 构造防重复下单 key。
     *
     * @param userId    用户ID
     * @param productId 商品ID
     * @return 防重复下单 key
     */
    private String buildRepeatOrderKey(Long userId, Long productId) {
        return RedisKeyConstants.ORDER_REPEAT_KEY_PREFIX + userId + ":" + productId;
    }

    /**
     * 构造订单主表对象。
     *
     * @param userId      用户ID
     * @param totalAmount 订单总金额
     * @return 订单主表对象
     */
    private Order buildOrder(Long userId, BigDecimal totalAmount) {
        Order order = new Order();
        order.setOrderNo(generateOrderNo());
        order.setUserId(userId);
        order.setTotalAmount(totalAmount);
        order.setStatus(ORDER_STATUS_CREATED);
        return order;
    }

    /**
     * 将订单实体转换为创建订单返回对象。
     *
     * @param order 订单实体
     * @return 创建订单返回对象
     */
    private OrderCreateVO toOrderCreateVO(Order order) {
        OrderCreateVO orderCreateVO = new OrderCreateVO();
        orderCreateVO.setOrderId(order.getId());
        orderCreateVO.setOrderNo(order.getOrderNo());
        orderCreateVO.setTotalAmount(order.getTotalAmount());
        orderCreateVO.setStatus(order.getStatus());
        return orderCreateVO;
    }

    /**
     * 查询订单详情。
     *
     * @param orderId 订单ID
     * @return 订单详情
     */
    public OrderDetailVO getOrderDetail(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND.getCode(), "订单不存在");
        }

        List<OrderItemVO> itemVOList = orderItemMapper.selectByOrderId(orderId)
                .stream()
                .map(this::toOrderItemVO)
                .toList();

        OrderDetailVO orderDetailVO = new OrderDetailVO();
        orderDetailVO.setOrderId(order.getId());
        orderDetailVO.setOrderNo(order.getOrderNo());
        orderDetailVO.setUserId(order.getUserId());
        orderDetailVO.setTotalAmount(order.getTotalAmount());
        orderDetailVO.setStatus(order.getStatus());
        orderDetailVO.setCreatedAt(order.getCreatedAt());
        orderDetailVO.setItems(itemVOList);
        return orderDetailVO;
    }

    /**
     * 查询指定用户的订单列表。
     *
     * @param userId 用户ID
     * @return 订单详情列表
     */
    public List<OrderDetailVO> listUserOrders(Long userId) {
        return orderMapper.selectByUserId(userId)
                .stream()
                .map(order -> getOrderDetail(order.getId()))
                .toList();
    }

    /**
     * 将订单明细实体转换为订单明细返回对象。
     *
     * @param orderItem 订单明细实体
     * @return 订单明细返回对象
     */
    private OrderItemVO toOrderItemVO(OrderItem orderItem) {
        OrderItemVO orderItemVO = new OrderItemVO();
        orderItemVO.setProductId(orderItem.getProductId());
        orderItemVO.setProductName(orderItem.getProductName());
        orderItemVO.setUnitPrice(orderItem.getUnitPrice());
        orderItemVO.setQuantity(orderItem.getQuantity());
        orderItemVO.setSubtotal(orderItem.getSubtotal());
        return orderItemVO;
    }

    /**
     * 生成业务订单号。
     *
     * @return 业务订单号
     */
    private String generateOrderNo() {
        // Demo 阶段使用时间戳加随机数生成订单号，后续高并发秒杀场景可替换为 Redis 序列或雪花算法。
        String timePart = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
        int randomPart = ThreadLocalRandom.current().nextInt(1000, 10000);
        return timePart + randomPart;
    }

    /**
     * 生成锁 value。
     *
     * @return 锁 value
     */
    private String generateLockValue() {
        return Thread.currentThread().getId() + ":" + System.nanoTime();
    }
}

package com.fundops.order.service;

import com.fundops.common.PageResult;
import com.fundops.common.NotFoundException;
import com.fundops.common.TooManyRequestsException;
import com.fundops.common.metrics.MetricsService;
import com.fundops.fund.entity.FundInfo;
import com.fundops.fund.mapper.FundMapper;
import com.fundops.order.dto.OrderResponse;
import com.fundops.order.entity.FundOrder;
import com.fundops.order.enums.OrderStatus;
import com.fundops.order.event.OrderCreatedEvent;
import com.fundops.order.mapper.OrderMapper;
import com.fundops.order.messaging.OrderEventProducer;
import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

// 订单核心业务
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    // 幂等结果缓存：userId + idempotencyKey -> orderNo
    private static final String ORDER_IDEM_KEY_PREFIX = "order:idem:";
    // 下单分布式锁：同一用户同一幂等键同一时刻只允许一个请求处理
    private static final String ORDER_LOCK_KEY_PREFIX = "order:lock:";
    // 下单限流：同一用户每分钟最多下单次数
    private static final String ORDER_RATE_KEY_PREFIX = "order:rate:";

    private static final Duration IDEM_TTL = Duration.ofHours(24);
    private static final Duration LOCK_TTL = Duration.ofSeconds(10);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);
    private static final int RATE_LIMIT_PER_MINUTE = 10;

    private final OrderMapper orderMapper;
    private final FundMapper fundMapper;
    private final UserMapper userMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final RedisLockService redisLockService;
    private final RateLimitService rateLimitService;
    private final OrderEventProducer orderEventProducer;
    private final MetricsService metricsService;

    public OrderService(OrderMapper orderMapper,
                        FundMapper fundMapper,
                        UserMapper userMapper,
                        StringRedisTemplate stringRedisTemplate,
                        RedisLockService redisLockService,
                        RateLimitService rateLimitService,
                        OrderEventProducer orderEventProducer,
                        MetricsService metricsService) {
        this.orderMapper = orderMapper;
        this.fundMapper = fundMapper;
        this.userMapper = userMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.redisLockService = redisLockService;
        this.rateLimitService = rateLimitService;
        this.orderEventProducer = orderEventProducer;
        this.metricsService = metricsService;
    }

    // 创建申购订单
    // READ COMMITTED：冲突恢复路径需要读到并发事务已提交的数据
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public FundOrder createOrder(Long userId, Long fundId, BigDecimal amount, String idempotencyKey) {
        metricsService.recordOrderCreated();

        // 0. 限流：同一用户每分钟最多 10 单
        if (!rateLimitService.tryAcquire(ORDER_RATE_KEY_PREFIX + userId,
                RATE_LIMIT_PER_MINUTE, RATE_WINDOW)) {
            metricsService.recordOrderFailed();
            throw new TooManyRequestsException("下单过于频繁，请稍后再试");
        }

        // 1. Redis 幂等缓存命中则直接返回，不打数据库
        FundOrder cached = findCachedOrder(userId, idempotencyKey);
        if (cached != null) {
            log.info("Redis 幂等命中: orderNo={}", cached.getOrderNo());
            return cached;
        }

        // 2. 数据库幂等预查
        FundOrder existing = findExistingOrder(userId, idempotencyKey);
        if (existing != null) {
            log.info("数据库幂等命中: orderNo={}", existing.getOrderNo());
            return existing;
        }

        // 3. 分布式锁：减少并发重复请求打到数据库（正确性仍由数据库唯一约束兜底）
        String lockKey = ORDER_LOCK_KEY_PREFIX + userId + ":" + idempotencyKey;
        String lockToken = redisLockService.tryLock(lockKey, LOCK_TTL);

        try {
            if (lockToken == null) {
                // 没抢到锁：说明已有请求在处理，短暂等待后重查一次
                sleepQuietly(50);
            }

            // 4. 双重检查：拿到锁之前可能已有请求完成下单
            FundOrder doubleCheck = findExistingOrder(userId, idempotencyKey);
            if (doubleCheck != null) {
                log.info("加锁后幂等命中: orderNo={}", doubleCheck.getOrderNo());
                return doubleCheck;
            }

            // 5. 校验 + 落库
            return doCreateOrder(userId, fundId, amount, idempotencyKey);
        } finally {
            redisLockService.unlock(lockKey, lockToken);
        }
    }

    // 真正的校验与落库逻辑
    private FundOrder doCreateOrder(Long userId, Long fundId, BigDecimal amount, String idempotencyKey) {
        // 校验用户（含停用检查）
        UserInfo user = userMapper.selectById(userId);
        if (user == null) {
            throw validationFailure("用户不存在");
        }
        if (user.getStatus() != 1) {
            throw validationFailure("账号已停用");
        }

        // 校验基金（含开放检查）
        FundInfo fund = fundMapper.selectById(fundId);
        if (fund == null) {
            throw validationFailure("基金不存在");
        }
        if (fund.getStatus() != 1) {
            throw validationFailure("基金未开放申购");
        }

        // 校验金额
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw validationFailure("申购金额必须大于0");
        }
        if (amount.compareTo(new BigDecimal("1000000")) > 0) {
            throw validationFailure("单笔申购金额不能超过100万");
        }

        String orderNo = generateOrderNo();
        FundOrder order = new FundOrder();
        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setFundId(fundId);
        order.setAmount(amount);
        order.setStatus(OrderStatus.PENDING);
        order.setIdempotencyKey(idempotencyKey);

        try {
            orderMapper.insert(order);
            // insert 后回填 createTime / updateTime（DB DEFAULT 值）
            order = orderMapper.selectByOrderNo(orderNo);
            cacheOrderNo(userId, idempotencyKey, orderNo);
            metricsService.recordOrderSuccess();
            log.info("订单创建成功: orderNo={}, userId={}, fundId={}, amount={}",
                    orderNo, userId, fundId, amount);

            // 发布订单创建事件（事务提交后由消费者推进状态）
            publishOrderCreatedEvent(order);
        } catch (DuplicateKeyException e) {
            // 并发下唯一约束冲突：另一个事务可能尚未提交，短暂重试查询
            log.warn("订单唯一约束冲突，重试查询已有订单: userId={}, idemKey={}", userId, idempotencyKey);
            FundOrder dup = retryFindExistingOrder(userId, idempotencyKey);
            if (dup != null) {
                cacheOrderNo(userId, idempotencyKey, dup.getOrderNo());
                // 如果已有订单还是 PENDING，可能是之前创建时事件发送失败，补偿发布
                if (dup.getStatus() == OrderStatus.PENDING) {
                    publishOrderCreatedEvent(dup);
                }
                return dup;
            }
            throw new IllegalStateException("订单创建失败，请重试");
        }

        return order;
    }

    // 业务校验失败：计入失败指标后抛出 400
    private IllegalArgumentException validationFailure(String message) {
        metricsService.recordOrderFailed();
        return new IllegalArgumentException(message);
    }

    // 发布订单创建事件到 RabbitMQ（在事务提交后发送，避免消费者查询时订单尚未落库）
    private void publishOrderCreatedEvent(FundOrder order) {
        try {
            OrderCreatedEvent event = new OrderCreatedEvent(
                    order.getOrderNo(),
                    order.getUserId(),
                    order.getFundId(),
                    order.getAmount(),
                    order.getIdempotencyKey(),
                    LocalDateTime.now().toString()
            );

            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                // 有事务时，注册同步回调，在事务提交后发送
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            orderEventProducer.publishOrderCreated(event);
                        } catch (Exception e) {
                            // 消息发布失败不能影响已提交的订单，仅记录日志
                            log.error("事务提交后发布订单事件失败: orderNo={}, error={}",
                                    order.getOrderNo(), e.getMessage());
                        }
                    }
                });
            } else {
                // 无事务时直接发送
                try {
                    orderEventProducer.publishOrderCreated(event);
                } catch (Exception e) {
                    log.error("发布订单事件失败: orderNo={}, error={}", order.getOrderNo(), e.getMessage());
                }
            }
        } catch (Exception e) {
            log.error("发布订单创建事件失败: orderNo={}, error={}", order.getOrderNo(), e.getMessage());
        }
    }

    // 先查 Redis 幂等缓存（只缓存 orderNo，避免读到过期的订单状态），再按订单号查库
    private FundOrder findCachedOrder(Long userId, String idempotencyKey) {
        String orderNo = getCachedOrderNo(userId, idempotencyKey);
        if (orderNo == null) {
            return null;
        }
        return orderMapper.selectByOrderNo(orderNo);
    }

    // 先查缓存再查库，命中数据库时回填缓存
    private FundOrder findExistingOrder(Long userId, String idempotencyKey) {
        FundOrder cached = findCachedOrder(userId, idempotencyKey);
        if (cached != null) {
            return cached;
        }
        FundOrder existing = orderMapper.selectByUserAndIdemKey(userId, idempotencyKey);
        if (existing != null) {
            cacheOrderNo(userId, idempotencyKey, existing.getOrderNo());
        }
        return existing;
    }

    private String getCachedOrderNo(Long userId, String idempotencyKey) {
        try {
            return stringRedisTemplate.opsForValue().get(idemCacheKey(userId, idempotencyKey));
        } catch (Exception e) {
            log.warn("读取幂等缓存失败，降级查询数据库: {}", e.getMessage());
            return null;
        }
    }

    private void cacheOrderNo(Long userId, String idempotencyKey, String orderNo) {
        try {
            stringRedisTemplate.opsForValue().set(idemCacheKey(userId, idempotencyKey), orderNo, IDEM_TTL);
        } catch (Exception e) {
            log.warn("写入幂等缓存失败: {}", e.getMessage());
        }
    }

    private String idemCacheKey(Long userId, String idempotencyKey) {
        return ORDER_IDEM_KEY_PREFIX + userId + ":" + idempotencyKey;
    }

    // 唯一约束冲突后，另一事务可能还没提交，短暂重试查询。
    // 隔离级别为 READ COMMITTED，普通 SELECT 即可读到已提交的数据，无需 FOR UPDATE（避免死锁）。
    private FundOrder retryFindExistingOrder(Long userId, String idempotencyKey) {
        for (int i = 0; i < 3; i++) {
            try {
                FundOrder order = orderMapper.selectByUserAndIdemKey(userId, idempotencyKey);
                if (order != null) {
                    return order;
                }
            } catch (Exception e) {
                log.warn("重试查询订单失败: {}", e.getMessage());
            }
            sleepQuietly(100);
        }
        return null;
    }

    // 按订单号查询（带数据归属校验，仅限本人或 ADMIN）
    public FundOrder getOrderByNo(String orderNo, Long currentUserId, boolean isAdmin) {
        FundOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }
        // 数据权限：本人 OR 管理员
        if (!order.getUserId().equals(currentUserId) && !isAdmin) {
            log.warn("越权访问订单: orderNo={}, 当前用户={}", orderNo, currentUserId);
            throw new NotFoundException("订单不存在");  // 返回 404 避免泄露订单存在性
        }
        return order;
    }

    // 分页查询用户订单（已在 Controller 限制了当前 userId，无越权风险）
    public PageResult<FundOrder> getOrdersByUser(Long userId, int page, int size) {
        int offset = (page - 1) * size;
        List<FundOrder> records = orderMapper.selectByUserId(userId, offset, size);
        long total = orderMapper.countByUserId(userId);
        int totalPages = (int) ((total + size - 1) / size);
        return new PageResult<>(page, size, total, totalPages, records);
    }

    // 管理员视图：分页查询全部用户订单（仅 Controller 判定 ADMIN 后调用）
    public PageResult<FundOrder> getAllOrders(int page, int size) {
        int offset = (page - 1) * size;
        List<FundOrder> records = orderMapper.selectAll(offset, size);
        long total = orderMapper.countAll();
        int totalPages = (int) ((total + size - 1) / size);
        return new PageResult<>(page, size, total, totalPages, records);
    }

    // ---- 实体 -> 对外 DTO：不暴露幂等键、补偿次数等内部字段 ----
    public OrderResponse toResponse(FundOrder order) {
        return toResponse(order, new HashMap<>());
    }

    public List<OrderResponse> toResponses(List<FundOrder> orders) {
        Map<Long, FundInfo> fundCache = new HashMap<>();
        return orders.stream().map(o -> toResponse(o, fundCache)).toList();
    }

    public PageResult<OrderResponse> toResponsePage(PageResult<FundOrder> page) {
        List<OrderResponse> records = toResponses(page.getRecords());
        return new PageResult<>(page.getPage(), page.getSize(), page.getTotal(),
                page.getTotalPages(), records);
    }

    private OrderResponse toResponse(FundOrder order, Map<Long, FundInfo> fundCache) {
        OrderResponse resp = new OrderResponse();
        resp.setId(order.getId());
        resp.setOrderNo(order.getOrderNo());
        resp.setUserId(order.getUserId());
        resp.setFundId(order.getFundId());
        FundInfo fund = resolveFund(order.getFundId(), fundCache);
        resp.setFundCode(fund == null ? null : fund.getFundCode());
        resp.setFundName(fund == null ? null : fund.getFundName());
        resp.setAmount(order.getAmount());
        resp.setStatus(order.getStatus());
        resp.setCreateTime(order.getCreateTime());
        resp.setUpdateTime(order.getUpdateTime());
        return resp;
    }

    // 基金信息取自真实基金数据；同一页内按 fundId 缓存，避免 N+1 重复查询
    private FundInfo resolveFund(Long fundId, Map<Long, FundInfo> cache) {
        if (fundId == null) {
            return null;
        }
        if (cache.containsKey(fundId)) {
            return cache.get(fundId);
        }
        FundInfo fund = fundMapper.selectById(fundId);
        cache.put(fundId, fund);
        return fund;
    }

    // 订单状态流转（内部方法，状态机校验 + 乐观锁）
    @Transactional
    public void updateOrderStatus(String orderNo, OrderStatus targetStatus) {
        FundOrder order = orderMapper.selectByOrderNo(orderNo);
        if (order == null) {
            throw new NotFoundException("订单不存在");
        }

        OrderStatus currentStatus = order.getStatus();
        if (!currentStatus.canTransitionTo(targetStatus)) {
            throw new IllegalArgumentException(
                    "订单状态不允许从 " + currentStatus + " 变更为 " + targetStatus);
        }

        int rows = orderMapper.updateStatus(orderNo, currentStatus.name(), targetStatus.name());
        if (rows == 0) {
            throw new IllegalStateException("订单状态更新失败，可能已被并发修改");
        }
        log.info("订单状态变更: orderNo={}, {} → {}", orderNo, currentStatus, targetStatus);
    }

    // 生成订单号：时间戳 + 6位随机数
    private String generateOrderNo() {
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        int random = ThreadLocalRandom.current().nextInt(100000, 999999);
        return timestamp + random;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

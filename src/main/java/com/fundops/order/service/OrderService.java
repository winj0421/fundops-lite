package com.fundops.order.service;

import com.fundops.common.PageResult;
import com.fundops.common.NotFoundException;
import com.fundops.fund.entity.FundInfo;
import com.fundops.fund.mapper.FundMapper;
import com.fundops.order.entity.FundOrder;
import com.fundops.order.enums.OrderStatus;
import com.fundops.order.mapper.OrderMapper;
import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

// 订单核心业务
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderMapper orderMapper;
    private final FundMapper fundMapper;
    private final UserMapper userMapper;

    public OrderService(OrderMapper orderMapper, FundMapper fundMapper, UserMapper userMapper) {
        this.orderMapper = orderMapper;
        this.fundMapper = fundMapper;
        this.userMapper = userMapper;
    }

    // 创建申购订单
    @Transactional
    public FundOrder createOrder(Long userId, Long fundId, BigDecimal amount, String idempotencyKey) {
        // 1. 幂等检查：同一用户同一幂等键直接返回已有订单
        FundOrder existing = orderMapper.selectByUserAndIdemKey(userId, idempotencyKey);
        if (existing != null) {
            log.info("幂等命中，返回已有订单: orderNo={}", existing.getOrderNo());
            return existing;
        }

        // 2. 校验用户（含停用检查）
        UserInfo user = userMapper.selectById(userId);
        if (user == null) {
            throw new IllegalArgumentException("用户不存在");
        }
        if (user.getStatus() != 1) {
            throw new IllegalArgumentException("账号已停用");
        }

        // 3. 校验基金（含开放检查）
        FundInfo fund = fundMapper.selectById(fundId);
        if (fund == null) {
            throw new IllegalArgumentException("基金不存在");
        }
        if (fund.getStatus() != 1) {
            throw new IllegalArgumentException("基金未开放申购");
        }

        // 4. 校验金额
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("申购金额必须大于0");
        }
        if (amount.compareTo(new BigDecimal("1000000")) > 0) {
            throw new IllegalArgumentException("单笔申购金额不能超过100万");
        }

        // 5. 生成订单号 + 创建订单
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
            log.info("订单创建成功: orderNo={}, userId={}, fundId={}, amount={}",
                    orderNo, userId, fundId, amount);
        } catch (DuplicateKeyException e) {
            // 并发下唯一约束冲突 → 查询已有订单返回
            log.warn("订单唯一约束冲突，查询已有订单: userId={}, idemKey={}", userId, idempotencyKey);
            FundOrder dup = orderMapper.selectByUserAndIdemKey(userId, idempotencyKey);
            if (dup != null) {
                return dup;
            }
            throw new IllegalStateException("订单创建失败，请重试");
        }

        return order;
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
}

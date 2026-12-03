package com.fundops.order.task;

import com.fundops.order.entity.FundOrder;
import com.fundops.order.event.OrderCreatedEvent;
import com.fundops.order.mapper.OrderMapper;
import com.fundops.order.messaging.OrderEventProducer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

// PENDING 订单补偿任务：定时扫描长时间未推进的订单，重新投递订单事件
@Component
public class OrderCompensationTask {

    private static final Logger log = LoggerFactory.getLogger(OrderCompensationTask.class);

    // 超过该分钟数仍为 PENDING 视为消息可能丢失
    private static final int STALE_MINUTES = 2;
    // 最大补偿次数，超过后置为 FAILED，避免无限重发
    private static final int MAX_COMPENSATE_TIMES = 3;
    // 单轮最多处理条数
    private static final int BATCH_SIZE = 20;
    // 消费幂等键前缀，与 OrderEventConsumer 保持一致
    private static final String CONSUMED_KEY_PREFIX = "mq:consumed:";

    private final OrderMapper orderMapper;
    private final OrderEventProducer orderEventProducer;
    private final StringRedisTemplate stringRedisTemplate;

    public OrderCompensationTask(OrderMapper orderMapper,
                                 OrderEventProducer orderEventProducer,
                                 StringRedisTemplate stringRedisTemplate) {
        this.orderMapper = orderMapper;
        this.orderEventProducer = orderEventProducer;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void compensatePendingOrders() {
        List<FundOrder> orders = orderMapper.selectStalePendingOrders(STALE_MINUTES, BATCH_SIZE);
        if (orders.isEmpty()) {
            return;
        }
        log.info("PENDING 订单补偿扫描: 命中 {} 条", orders.size());
        for (FundOrder order : orders) {
            try {
                compensate(order);
            } catch (Exception e) {
                log.error("PENDING 订单补偿失败: orderNo={}, error={}", order.getOrderNo(), e.getMessage());
            }
        }
    }

    private void compensate(FundOrder order) {
        int attempts = order.getCompensateCount() == null ? 0 : order.getCompensateCount();

        // 补偿次数耗尽仍未推进，判定失败（仅 PENDING 可变更）
        if (attempts >= MAX_COMPENSATE_TIMES) {
            int rows = orderMapper.markFailedIfPending(order.getOrderNo());
            if (rows > 0) {
                log.error("PENDING 订单补偿次数耗尽，置为 FAILED: orderNo={}, attempts={}",
                        order.getOrderNo(), attempts);
            }
            return;
        }

        // 先记一次补偿次数（同时刷新 update_time，避免下一轮立刻重复处理），再重发事件
        orderMapper.incrementCompensateCount(order.getOrderNo());

        // 订单仍为 PENDING 说明历史消费并未真正完成，清掉残留的消费幂等键，否则重投会被直接跳过
        try {
            stringRedisTemplate.delete(CONSUMED_KEY_PREFIX + order.getOrderNo());
        } catch (Exception e) {
            log.warn("清除消费幂等键失败: orderNo={}, error={}", order.getOrderNo(), e.getMessage());
        }

        OrderCreatedEvent event = new OrderCreatedEvent(
                order.getOrderNo(),
                order.getUserId(),
                order.getFundId(),
                order.getAmount(),
                order.getIdempotencyKey(),
                LocalDateTime.now().toString()
        );
        orderEventProducer.publishOrderCreated(event);
        log.warn("PENDING 订单重新投递: orderNo={}, 第 {} 次补偿", order.getOrderNo(), attempts + 1);
    }
}

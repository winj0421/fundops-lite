package com.fundops.order.messaging;

import com.fundops.common.metrics.MetricsService;
import com.fundops.order.enums.OrderStatus;
import com.fundops.order.event.OrderCreatedEvent;
import com.fundops.order.service.OrderService;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;

// 订单事件消费者：手动 ACK + 消费幂等 + 重试机制
@Component
public class OrderEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventConsumer.class);

    // 消费幂等 key：mq:consumed:{orderNo}
    private static final String CONSUMED_KEY_PREFIX = "mq:consumed:";
    private static final Duration CONSUMED_TTL = Duration.ofHours(24);
    // 重试次数 header key
    private static final String RETRY_COUNT_HEADER = "x-retry-count";
    private static final int MAX_RETRY = 3;

    private final OrderService orderService;
    private final StringRedisTemplate stringRedisTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final MetricsService metricsService;

    public OrderEventConsumer(OrderService orderService,
                              StringRedisTemplate stringRedisTemplate,
                              RabbitTemplate rabbitTemplate,
                              MetricsService metricsService) {
        this.orderService = orderService;
        this.stringRedisTemplate = stringRedisTemplate;
        this.rabbitTemplate = rabbitTemplate;
        this.metricsService = metricsService;
    }

    @RabbitListener(queues = RabbitConfig.ORDER_PROCESS_QUEUE, ackMode = "MANUAL")
    public void handleOrderCreated(OrderCreatedEvent event,
                                   Channel channel,
                                   @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                                   @Header(value = RETRY_COUNT_HEADER, required = false) Integer retryCount) throws IOException {

        int currentRetry = retryCount == null ? 0 : retryCount;
        String orderNo = event.getOrderNo();
        String consumedKey = CONSUMED_KEY_PREFIX + orderNo;

        log.info("收到订单事件: orderNo={}, retry={}", orderNo, currentRetry);

        try {
            // 1. 消费幂等检查：已处理过的消息直接 ACK
            Boolean isNew = stringRedisTemplate.opsForValue().setIfAbsent(consumedKey, "1", CONSUMED_TTL);
            if (Boolean.FALSE.equals(isNew)) {
                log.info("订单事件已消费，跳过: orderNo={}", orderNo);
                channel.basicAck(deliveryTag, false);
                return;
            }

            // 2. 业务处理：订单状态流转 PENDING -> PROCESSING -> SUCCESS
            orderService.updateOrderStatus(orderNo, OrderStatus.PROCESSING);
            // 模拟业务处理耗时
            Thread.sleep(100);
            orderService.updateOrderStatus(orderNo, OrderStatus.SUCCESS);

            // 3. 处理成功，手动 ACK
            channel.basicAck(deliveryTag, false);
            metricsService.recordMqConsumed();
            log.info("订单事件处理完成: orderNo={}", orderNo);

        } catch (Exception e) {
            metricsService.recordMqConsumeFailed();
            log.error("订单事件处理失败: orderNo={}, retry={}, error={}", orderNo, currentRetry, e.getMessage());

            // 业务失败时删除消费幂等键，允许重试时重新处理
            try {
                stringRedisTemplate.delete(consumedKey);
            } catch (Exception ex) {
                log.warn("删除消费幂等键失败: {}", ex.getMessage());
            }

            // 4. 失败处理：重试或进入死信队列
            if (currentRetry < MAX_RETRY) {
                // 重试：用 rabbitTemplate 重新发送，携带重试次数 header
                rabbitTemplate.convertAndSend(
                        RabbitConfig.ORDER_EXCHANGE,
                        RabbitConfig.ORDER_CREATED_ROUTING_KEY,
                        event,
                        msg -> {
                            msg.getMessageProperties().setHeader(RETRY_COUNT_HEADER, currentRetry + 1);
                            msg.getMessageProperties().setDeliveryMode(
                                    org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
                            return msg;
                        }
                );
                channel.basicAck(deliveryTag, false);
                log.warn("订单事件重试: orderNo={}, 第 {} 次重试", orderNo, currentRetry + 1);
            } else {
                // 超过最大重试次数：拒绝并不重新入队，进入死信队列
                channel.basicNack(deliveryTag, false, false);
                metricsService.recordMqDlq();
                log.error("订单事件进入死信队列: orderNo={}, 已重试 {} 次", orderNo, MAX_RETRY);
            }
        }
    }
}

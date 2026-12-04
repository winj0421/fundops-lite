package com.fundops.order.messaging;

import com.fundops.common.trace.TraceIdFilter;
import com.fundops.order.event.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

// 订单事件生产者：发送订单创建消息到 RabbitMQ
@Service
public class OrderEventProducer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventProducer.class);

    private final RabbitTemplate rabbitTemplate;

    public OrderEventProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    // 发布订单创建事件（持久化消息），并把当前 HTTP 线程的 TraceId 写入消息头，供消费者恢复
    public void publishOrderCreated(OrderCreatedEvent event) {
        String traceId = MDC.get(TraceIdFilter.TRACE_ID);
        log.info("发布订单创建事件: orderNo={}, userId={}", event.getOrderNo(), event.getUserId());
        rabbitTemplate.convertAndSend(
                RabbitConfig.ORDER_EXCHANGE,
                RabbitConfig.ORDER_CREATED_ROUTING_KEY,
                event,
                msg -> {
                    if (traceId != null) {
                        msg.getMessageProperties().setHeader(TraceIdFilter.TRACE_ID_HEADER, traceId);
                    }
                    msg.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    return msg;
                }
        );
    }
}

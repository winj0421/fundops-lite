package com.fundops.order.messaging;

import com.fundops.common.trace.TraceIdFilter;
import com.fundops.order.entity.OrderEventDeadLetter;
import com.fundops.order.event.OrderCreatedEvent;
import com.fundops.order.mapper.OrderEventDeadLetterMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.rabbitmq.client.Channel;
import java.io.IOException;

// 死信队列消费者：将处理失败的消息落库，便于人工排查或后续补偿
@Component
public class OrderDlqConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderDlqConsumer.class);

    // 重试次数 header key，与生产者/消费者保持一致
    private static final String RETRY_COUNT_HEADER = "x-retry-count";

    private final OrderEventDeadLetterMapper deadLetterMapper;

    public OrderDlqConsumer(OrderEventDeadLetterMapper deadLetterMapper) {
        this.deadLetterMapper = deadLetterMapper;
    }

    @RabbitListener(queues = RabbitConfig.DLQ_QUEUE, ackMode = "MANUAL")
    public void handleDeadLetter(OrderCreatedEvent event,
                                 Channel channel,
                                 @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
                                 @Header(value = RETRY_COUNT_HEADER, required = false) Integer retryCount,
                                 @Header(value = TraceIdFilter.TRACE_ID_HEADER, required = false) String traceIdHeader) throws IOException {
        // 恢复原始 TraceId，使死信日志可追溯到产生该消息的 HTTP 请求
        String traceId = TraceIdFilter.resolveOrGenerate(traceIdHeader);
        MDC.put(TraceIdFilter.TRACE_ID, traceId);

        String orderNo = event.getOrderNo();
        int retries = retryCount == null ? 0 : retryCount;

        log.error("死信队列收到订单事件: orderNo={}, userId={}, fundId={}, retry={}",
                orderNo, event.getUserId(), event.getFundId(), retries);

        try {
            OrderEventDeadLetter record = new OrderEventDeadLetter();
            record.setOrderNo(orderNo);
            record.setUserId(event.getUserId());
            record.setFundId(event.getFundId());
            record.setAmount(event.getAmount());
            record.setRetryCount(retries);
            record.setErrorMessage("重试 " + retries + " 次后仍未处理成功，转入死信");
            record.setStatus("UNHANDLED");
            deadLetterMapper.insert(record);
            log.info("死信消息已落库: orderNo={}, id={}", orderNo, record.getId());
        } catch (Exception e) {
            // 落库失败不影响 ACK，避免同一条消息反复投递形成死循环
            log.error("死信消息落库失败: orderNo={}, error={}", orderNo, e.getMessage());
        }

        // 死信消息直接 ACK，不再重试
        channel.basicAck(deliveryTag, false);
        // 消费线程来自线程池，必须清理 MDC
        MDC.remove(TraceIdFilter.TRACE_ID);
    }
}

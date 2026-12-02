package com.fundops.order.messaging;

import com.fundops.order.event.OrderCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import com.rabbitmq.client.Channel;
import java.io.IOException;

// 死信队列消费者：记录处理失败的消息，便于人工排查或后续补偿
@Component
public class OrderDlqConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderDlqConsumer.class);

    @RabbitListener(queues = RabbitConfig.DLQ_QUEUE, ackMode = "MANUAL")
    public void handleDeadLetter(OrderCreatedEvent event,
                                 Channel channel,
                                 @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        String orderNo = event.getOrderNo();
        log.error("死信队列收到订单事件: orderNo={}, userId={}, fundId={}",
                orderNo, event.getUserId(), event.getFundId());

        // TODO: 后续可扩展为写入 order_event_dead_letter 表，供人工处理

        // 死信消息直接 ACK，不再重试
        channel.basicAck(deliveryTag, false);
    }
}

package com.fundops.order.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// RabbitMQ 队列、交换机、绑定关系配置
@Configuration
public class RabbitConfig {

    // 订单事件交换机（Topic 类型，持久化）
    public static final String ORDER_EXCHANGE = "fund.order.exchange";
    // 订单创建路由键
    public static final String ORDER_CREATED_ROUTING_KEY = "order.created";
    // 订单处理队列（持久化，自动删除 = false）
    public static final String ORDER_PROCESS_QUEUE = "fund.order.process.queue";
    // 死信交换机
    public static final String DLX_EXCHANGE = "fund.order.dlx";
    // 死信路由键
    public static final String DLX_ROUTING_KEY = "order.dlx";
    // 死信队列
    public static final String DLQ_QUEUE = "fund.order.dlq.queue";

    @Bean
    public TopicExchange orderExchange() {
        return ExchangeBuilder.topicExchange(ORDER_EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue orderProcessQueue() {
        return QueueBuilder.durable(ORDER_PROCESS_QUEUE)
                // 设置死信交换机：消息被拒绝（requeue=false）或过期时进入死信
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DLX_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding orderProcessBinding() {
        return BindingBuilder.bind(orderProcessQueue())
                .to(orderExchange())
                .with(ORDER_CREATED_ROUTING_KEY);
    }

    @Bean
    public TopicExchange dlxExchange() {
        return ExchangeBuilder.topicExchange(DLX_EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue dlqQueue() {
        return QueueBuilder.durable(DLQ_QUEUE).build();
    }

    @Bean
    public Binding dlqBinding() {
        return BindingBuilder.bind(dlqQueue())
                .to(dlxExchange())
                .with(DLX_ROUTING_KEY);
    }

    @Bean
    public JacksonJsonMessageConverter jacksonJsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jacksonJsonMessageConverter());
        // 生产者确认模式：异步回调
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                System.err.println("消息发送失败: " + cause);
            }
        });
        // 消息返回模式：消息无法路由到队列时回调
        template.setReturnsCallback(returned -> {
            System.err.println("消息未路由到队列: " + returned.getMessage());
        });
        return template;
    }
}

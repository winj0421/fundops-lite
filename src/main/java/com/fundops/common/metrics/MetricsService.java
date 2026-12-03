package com.fundops.common.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;

/**
 * 业务指标埋点服务
 * 统一管理系统自定义指标，便于 Prometheus 采集
 */
@Service
public class MetricsService {

    private final Counter orderCreatedCounter;
    private final Counter orderSuccessCounter;
    private final Counter orderFailedCounter;
    private final Counter cacheHitCounter;
    private final Counter cacheMissCounter;
    private final Counter mqConsumedCounter;
    private final Counter mqConsumeFailedCounter;
    private final Counter mqDlqCounter;

    public MetricsService(MeterRegistry registry) {
        this.orderCreatedCounter = Counter.builder("fundops.order.created")
                .description("订单创建总数")
                .register(registry);
        this.orderSuccessCounter = Counter.builder("fundops.order.success")
                .description("订单创建成功数")
                .register(registry);
        this.orderFailedCounter = Counter.builder("fundops.order.failed")
                .description("订单创建失败数")
                .register(registry);
        this.cacheHitCounter = Counter.builder("fundops.cache.hit")
                .description("缓存命中数")
                .register(registry);
        this.cacheMissCounter = Counter.builder("fundops.cache.miss")
                .description("缓存未命中数")
                .register(registry);
        this.mqConsumedCounter = Counter.builder("fundops.mq.consumed")
                .description("MQ 消息消费成功数")
                .register(registry);
        this.mqConsumeFailedCounter = Counter.builder("fundops.mq.consume.failed")
                .description("MQ 消息消费失败数")
                .register(registry);
        this.mqDlqCounter = Counter.builder("fundops.mq.dlq")
                .description("进入死信队列的消息数")
                .register(registry);
    }

    public void recordOrderCreated() {
        orderCreatedCounter.increment();
    }

    public void recordOrderSuccess() {
        orderSuccessCounter.increment();
    }

    public void recordOrderFailed() {
        orderFailedCounter.increment();
    }

    public void recordCacheHit() {
        cacheHitCounter.increment();
    }

    public void recordCacheMiss() {
        cacheMissCounter.increment();
    }

    public void recordMqConsumed() {
        mqConsumedCounter.increment();
    }

    public void recordMqConsumeFailed() {
        mqConsumeFailedCounter.increment();
    }

    public void recordMqDlq() {
        mqDlqCounter.increment();
    }
}

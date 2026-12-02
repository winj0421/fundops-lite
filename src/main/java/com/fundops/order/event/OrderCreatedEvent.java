package com.fundops.order.event;

import java.io.Serializable;
import java.math.BigDecimal;

// 订单创建事件，作为消息体发送到 RabbitMQ
public class OrderCreatedEvent implements Serializable {

    private String orderNo;
    private Long userId;
    private Long fundId;
    private BigDecimal amount;
    private String idempotencyKey;
    private String timestamp;

    public OrderCreatedEvent() {
    }

    public OrderCreatedEvent(String orderNo, Long userId, Long fundId,
                              BigDecimal amount, String idempotencyKey, String timestamp) {
        this.orderNo = orderNo;
        this.userId = userId;
        this.fundId = fundId;
        this.amount = amount;
        this.idempotencyKey = idempotencyKey;
        this.timestamp = timestamp;
    }

    public String getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(String orderNo) {
        this.orderNo = orderNo;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getFundId() {
        return fundId;
    }

    public void setFundId(Long fundId) {
        this.fundId = fundId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "OrderCreatedEvent{" +
                "orderNo='" + orderNo + '\'' +
                ", userId=" + userId +
                ", fundId=" + fundId +
                ", amount=" + amount +
                ", idempotencyKey='" + idempotencyKey + '\'' +
                ", timestamp='" + timestamp + '\'' +
                '}';
    }
}

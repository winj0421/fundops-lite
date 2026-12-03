package com.fundops.order.entity;

import com.fundops.order.enums.OrderStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class FundOrder {

    private Long id;

    private String orderNo;

    private Long userId;

    private Long fundId;

    private BigDecimal amount;

    private OrderStatus status;

    // 补偿任务重发消息的次数（达到上限仍为 PENDING 则置为 FAILED）
    private Integer compensateCount;

    private String idempotencyKey;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

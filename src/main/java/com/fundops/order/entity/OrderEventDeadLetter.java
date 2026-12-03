package com.fundops.order.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// 订单事件死信记录：消息重试耗尽后落库，供人工排查或补偿
@Data
public class OrderEventDeadLetter {

    private Long id;

    private String orderNo;

    private Long userId;

    private Long fundId;

    private BigDecimal amount;

    // 进入死信前的重试次数
    private Integer retryCount;

    private String errorMessage;

    // 处理状态：UNHANDLED / HANDLED
    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}

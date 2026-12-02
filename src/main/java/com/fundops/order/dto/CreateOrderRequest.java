package com.fundops.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

// 创建订单请求
public class CreateOrderRequest {

    @NotNull(message = "基金ID不能为空")
    private Long fundId;

    @NotNull(message = "申购金额不能为空")
    @DecimalMin(value = "0.01", message = "申购金额必须大于0")
    private BigDecimal amount;

    @NotNull(message = "幂等键不能为空")
    private String idempotencyKey;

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
}

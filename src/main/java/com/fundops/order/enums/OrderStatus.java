package com.fundops.order.enums;

// 订单状态枚举
public enum OrderStatus {
    PENDING("待处理"),
    PROCESSING("处理中"),
    SUCCESS("成功"),
    FAILED("失败"),
    CANCELLED("已取消");

    private final String description;

    OrderStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    // 判断是否可以转换到目标状态
    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PENDING -> target == PROCESSING || target == CANCELLED;
            case PROCESSING -> target == SUCCESS || target == FAILED;
            // 终态不可再变
            case SUCCESS, FAILED, CANCELLED -> false;
        };
    }
}

package com.fundops.order.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// 订单状态机单元测试
class OrderStatusTest {

    @Test
    @DisplayName("PENDING 只能流转到 PROCESSING 或 CANCELLED")
    void pendingTransitions() {
        assertTrue(OrderStatus.PENDING.canTransitionTo(OrderStatus.PROCESSING));
        assertTrue(OrderStatus.PENDING.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.PENDING.canTransitionTo(OrderStatus.SUCCESS));
        assertFalse(OrderStatus.PENDING.canTransitionTo(OrderStatus.FAILED));
    }

    @Test
    @DisplayName("PROCESSING 只能流转到 SUCCESS 或 FAILED")
    void processingTransitions() {
        assertTrue(OrderStatus.PROCESSING.canTransitionTo(OrderStatus.SUCCESS));
        assertTrue(OrderStatus.PROCESSING.canTransitionTo(OrderStatus.FAILED));
        assertFalse(OrderStatus.PROCESSING.canTransitionTo(OrderStatus.PENDING));
        assertFalse(OrderStatus.PROCESSING.canTransitionTo(OrderStatus.CANCELLED));
    }

    @Test
    @DisplayName("终态不可再流转")
    void terminalStatesAreFinal() {
        for (OrderStatus target : OrderStatus.values()) {
            assertFalse(OrderStatus.SUCCESS.canTransitionTo(target));
            assertFalse(OrderStatus.FAILED.canTransitionTo(target));
            assertFalse(OrderStatus.CANCELLED.canTransitionTo(target));
        }
    }
}

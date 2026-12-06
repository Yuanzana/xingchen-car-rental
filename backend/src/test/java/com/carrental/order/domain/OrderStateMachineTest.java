package com.carrental.order.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderStateMachineTest {

    @Test
    void 正常流转() {
        assertTrue(OrderStateMachine.canTransit(10, 20));
        assertTrue(OrderStateMachine.canTransit(20, 30));
        assertTrue(OrderStateMachine.canTransit(30, 40));
        assertTrue(OrderStateMachine.canTransit(40, 50));
    }

    @Test
    void 不允许跳级() {
        assertFalse(OrderStateMachine.canTransit(10, 30));
        assertFalse(OrderStateMachine.canTransit(20, 50));
        assertThrows(RuntimeException.class, () -> OrderStateMachine.assertTransit(10, 50));
    }

    @Test
    void 终态不可再流转() {
        assertFalse(OrderStateMachine.canTransit(50, 60));
        assertFalse(OrderStateMachine.canTransit(60, 20));
        assertFalse(OrderStateMachine.canTransit(80, 50));
    }

    @Test
    void 退款链路() {
        assertTrue(OrderStateMachine.canTransit(20, 70));
        assertTrue(OrderStateMachine.canTransit(70, 80));
        assertThrows(RuntimeException.class, () -> OrderStateMachine.assertTransit(70, 50));
    }

    @Test
    void 中文标签() {
        assertEquals("待支付", OrderStateMachine.label(10));
        assertEquals("已完成", OrderStateMachine.label(50));
    }
}

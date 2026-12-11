package com.example.evt.event;

import lombok.Getter;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * 订单创建事件：带 mode 字段决定哪个矩阵监听器消费（condition SpEL 过滤）。
 */
@Getter
@ToString
public class OrderCreatedEvent {

    private final String mode;
    private final Long orderId;
    private final String orderNo;
    private final LocalDateTime createdAt;

    public OrderCreatedEvent(String mode, Long orderId, String orderNo) {
        this.mode = mode;
        this.orderId = orderId;
        this.orderNo = orderNo;
        this.createdAt = LocalDateTime.now();
    }
}

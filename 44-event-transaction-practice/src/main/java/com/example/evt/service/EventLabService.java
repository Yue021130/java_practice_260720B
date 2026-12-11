package com.example.evt.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.evt.entity.EventRecord;
import com.example.evt.entity.Order;
import com.example.evt.event.OrderCreatedEvent;
import com.example.evt.mapper.EventRecordMapper;
import com.example.evt.mapper.OrderMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 矩阵实验服务：同一件事（创建订单 + 发布事件），两条发布路径
 * （有事务 / 无事务）× 6 种监听器 = 完整的异常 × 事务行为矩阵。
 */
@Slf4j
@Service
public class EventLabService {

    private final OrderMapper orderMapper;
    private final EventRecordMapper eventRecordMapper;
    private final ApplicationEventPublisher publisher;

    public EventLabService(OrderMapper orderMapper,
                           EventRecordMapper eventRecordMapper,
                           ApplicationEventPublisher publisher) {
        this.orderMapper = orderMapper;
        this.eventRecordMapper = eventRecordMapper;
        this.publisher = publisher;
    }

    /** 有事务路径：多数矩阵组合走这里（回滚才有「主」可回） */
    @Transactional(rollbackFor = Exception.class)
    public Order createWithTx(String mode) {
        Order order = insertOrder(mode);
        publisher.publishEvent(new OrderCreatedEvent(mode, order.getId(), order.getOrderNo()));
        return order;
    }

    /** 无事务路径：SYNC_THROW 专用——异常直接传播，不存在回滚 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Order createWithoutTx(String mode) {
        Order order = insertOrder(mode);
        publisher.publishEvent(new OrderCreatedEvent(mode, order.getId(), order.getOrderNo()));
        return order;
    }

    private Order insertOrder(String mode) {
        Order order = new Order();
        order.setOrderNo(mode + "-" + System.currentTimeMillis());
        order.setUsername("admin");
        order.setAmount(new BigDecimal("99.00"));
        order.setCreateTime(LocalDateTime.now());
        orderMapper.insert(order);
        return order;
    }

    /** 结果判定：订单落库了吗？消费记录落库了吗？ */
    public LabOutcome checkOutcome(String mode, String orderNo, boolean asyncMode) {
        Long orderCount = orderMapper.selectCount(
                new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
        Long recordCount = eventRecordMapper.selectCount(
                new LambdaQueryWrapper<EventRecord>()
                        .eq(EventRecord::getMode, mode)
                        .eq(EventRecord::getOrderNo, orderNo));
        return new LabOutcome(
                orderCount != null && orderCount > 0,
                recordCount == null ? 0 : recordCount,
                asyncMode);
    }

    @Value
    public static class LabOutcome {
        /** 订单是否落库（回滚与否的直接证据） */
        boolean orderPersisted;
        /** 监听器消费记录条数（0 = 监听器没执行或记录随事务回滚） */
        long recordCount;
        /** 异步模式：记录可能有延迟 */
        boolean asyncMode;
    }
}

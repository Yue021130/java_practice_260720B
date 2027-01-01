package com.example.lcx.demo;

import com.example.lcx.entity.Order;
import com.example.lcx.mapper.OrderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 演示业务：下单/查询的日志都打身份标签。
 */
@Slf4j
@Service
public class OrderService {

    private final OrderMapper orderMapper;

    public OrderService(OrderMapper orderMapper) {
        this.orderMapper = orderMapper;
    }

    public Order create(BigDecimal amount) {
        log.info("下单：金额 {}", amount);   // 这行日志的 MDC 由 LogContextFilter 注入
        Order order = new Order();
        order.setOrderNo("ORD-" + System.currentTimeMillis());
        order.setAmount(amount);
        order.setCreateTime(LocalDateTime.now());
        orderMapper.insert(order);
        log.info("下单成功：orderNo={}", order.getOrderNo());
        return order;
    }

    public Order get(Long id) {
        log.info("查询订单 id={}", id);
        return orderMapper.selectById(id);
    }
}

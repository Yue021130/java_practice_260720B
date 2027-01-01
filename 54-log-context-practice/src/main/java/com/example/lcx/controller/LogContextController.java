package com.example.lcx.controller;

import com.example.lcx.common.Result;
import com.example.lcx.demo.OrderService;
import com.example.lcx.entity.Order;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * 日志上下文演示：登录态操作 → 日志带身份标签。
 */
@Tag(name = "日志上下文实验室")
@RestController
@RequestMapping("/api/demo")
public class LogContextController {

    private final OrderService orderService;

    public LogContextController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "下单（登录态：日志带 userId/IP/路径）")
    @PostMapping("/order")
    public Result<Order> create(@RequestParam(defaultValue = "99.00") BigDecimal amount) {
        return Result.ok(orderService.create(amount));
    }

    @Operation(summary = "查订单")
    @GetMapping("/order/{id}")
    public Result<Order> get(@PathVariable Long id) {
        return Result.ok(orderService.get(id));
    }
}

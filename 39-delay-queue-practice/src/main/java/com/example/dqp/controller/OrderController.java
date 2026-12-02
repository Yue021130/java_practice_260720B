package com.example.dqp.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.dqp.common.Result;
import com.example.dqp.dto.OrderSaveDTO;
import com.example.dqp.dto.OrderVO;
import com.example.dqp.entity.Order;
import com.example.dqp.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订单接口：创建（入延迟队列）、支付、分页、详情。
 *
 * <p>除登录外所有接口都需要有效 JWT（Sa-Token 拦截器全局校验），
 * 当前登录人从 StpUtil 解析，不接收前端传参，防止伪造下单人。</p>
 */
@Tag(name = "订单管理", description = "订单创建（入延迟队列）、支付、分页、详情")
@RestController
@RequestMapping("/api/order")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "创建订单", description = "落库后写入 Redis 延迟队列，到期未支付自动取消")
    @PostMapping
    public Result<OrderVO> create(@Validated @RequestBody OrderSaveDTO dto) {
        return Result.ok(orderService.create(dto, StpUtil.getLoginIdAsString()));
    }

    @Operation(summary = "支付订单", description = "条件更新 PENDING_PAY → PAID，重复支付/已取消会报错")
    @PostMapping("/{id}/pay")
    public Result<Void> pay(@PathVariable Long id) {
        orderService.pay(id);
        return Result.ok();
    }

    @Operation(summary = "订单分页", description = "支持按订单号模糊、状态精确过滤")
    @GetMapping("/page")
    public Result<com.baomidou.mybatisplus.extension.plugins.pagination.Page<Order>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String status) {
        return Result.ok(orderService.page(current, size, orderNo, status));
    }

    @Operation(summary = "订单详情", description = "按主键查询订单")
    @GetMapping("/{id}")
    public Result<Order> detail(@PathVariable Long id) {
        return Result.ok(orderService.detail(id));
    }
}

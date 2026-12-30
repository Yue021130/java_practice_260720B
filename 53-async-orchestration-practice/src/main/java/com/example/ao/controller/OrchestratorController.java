package com.example.ao.controller;

import com.example.ao.common.Result;
import com.example.ao.orchestration.Orchestrator;
import com.example.ao.service.OrderOrchestrationService;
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
 * 编排实验接口：下单触发三任务编排，演示失败/超时。
 */
@Tag(name = "编排实验室")
@RestController
@RequestMapping("/api/order")
public class OrchestratorController {

    private final OrderOrchestrationService orchestrationService;

    public OrchestratorController(OrderOrchestrationService orchestrationService) {
        this.orchestrationService = orchestrationService;
    }

    @Operation(summary = "下单编排（并行：发券/积分/通知）")
    @PostMapping("/create")
    public Result<Orchestrator.OrchestrationResult> create(
            @RequestParam(defaultValue = "99.00") BigDecimal amount,
            @RequestParam(defaultValue = "false") boolean failCoupon,
            @RequestParam(defaultValue = "false") boolean failPoints,
            @RequestParam(defaultValue = "0") long slowNotifyMs) {
        return Result.ok(orchestrationService.placeOrder(amount, failCoupon, failPoints, slowNotifyMs));
    }

    @Operation(summary = "订单分页")
    @GetMapping("/page")
    public Result<com.baomidou.mybatisplus.core.metadata.IPage<com.example.ao.entity.Order>> page(
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(orchestrationService.page(current, size));
    }

    @Operation(summary = "订单详情")
    @GetMapping("/{id}")
    public Result<com.example.ao.entity.Order> detail(@PathVariable Long id) {
        return Result.ok(orchestrationService.getOrder(id));
    }
}

package com.example.sal.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.sal.alert.AlertService;
import com.example.sal.alert.SensitiveOp;
import com.example.sal.common.Result;
import com.example.sal.entity.Order;
import com.example.sal.mapper.OrderMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 告警实验室接口：制造 ERROR / 触发敏感操作 / 正常业务对照 / 时效统计。
 */
@Slf4j
@Tag(name = "告警实验室")
@RestController
@RequestMapping("/api/lab")
public class AlertLabController {

    private final OrderMapper orderMapper;
    private final AlertService alertService;

    public AlertLabController(OrderMapper orderMapper, AlertService alertService) {
        this.orderMapper = orderMapper;
        this.alertService = alertService;
    }

    @Operation(summary = "制造异常：ERROR 日志秒级推送钉钉/企微")
    @PostMapping("/make-error")
    public Result<String> makeError() {
        try {
            throw new IllegalStateException("模拟支付网关超时 trace=" + System.currentTimeMillis());
        } catch (IllegalStateException e) {
            log.error("支付回调处理失败", e);
        }
        return Result.ok("ERROR 日志已产生：经 AsyncAppender → AlertService 秒级推送（未配置 webhook 时看 alert_record 表记录）");
    }

    @Operation(summary = "制造大量 ERROR：验证冷却限频（1 分钟只推一次）")
    @PostMapping("/make-errors")
    public Result<String> makeErrors(@RequestParam(defaultValue = "10") int count) {
        for (int i = 0; i < count; i++) {
            log.error("批量模拟异常 #{}, trace={}", i, System.currentTimeMillis());
        }
        return Result.ok(count + " 条 ERROR 已产生：冷却窗口内只推送了第一条（防轰炸）");
    }

    @Operation(summary = "正常业务操作（对照：INFO 不告警）")
    @PostMapping("/normal-op")
    public Result<String> normalOp() {
        log.info("普通查询操作，不产生告警");
        return Result.ok("INFO 日志已产生：不触发告警（级别过滤）");
    }

    @Operation(summary = "敏感操作：删除订单（@SensitiveOp 触发实时告警）")
    @SensitiveOp("删除订单")
    @DeleteMapping("/order/{id}")
    public Result<String> deleteOrder(@PathVariable Long id) {
        orderMapper.deleteById(id);
        return Result.ok("订单 " + id + " 已删除，敏感操作告警已推送");
    }

    @Operation(summary = "初始化订单数据")
    @PostMapping("/order/init")
    public Result<String> initOrders() {
        for (int i = 1; i <= 5; i++) {
            Order order = new Order();
            order.setOrderNo("ORDER-" + i);
            order.setAmount(BigDecimal.valueOf(ThreadLocalRandom.current().nextDouble(10, 1000)).setScale(2, BigDecimal.ROUND_HALF_UP));
            order.setCreateTime(LocalDateTime.now());
            orderMapper.insert(order);
        }
        return Result.ok("已生成 5 条订单");
    }

    @Operation(summary = "订单列表")
    @GetMapping("/order/page")
    public Result<Page<Order>> orders(@RequestParam(defaultValue = "1") long current,
                                      @RequestParam(defaultValue = "10") long size) {
        return Result.ok(orderMapper.selectPage(new Page<>(current, size), new LambdaQueryWrapper<>()));
    }

    @Operation(summary = "发现时效：最近一条告警的产生→推送实测耗时")
    @GetMapping("/latency")
    public Result<Map<String, Object>> latency() {
        Map<String, Object> map = new HashMap<>();
        AlertService.Latency last = alertService.getLastLatency();
        if (last == null) {
            map.put("note", "还没有产生过告警——先点「制造异常」");
            return Result.ok(map);
        }
        map.put("elapsedMs", last.getElapsedNanos() / 1_000_000.0);
        map.put("anySuccess", last.isAnySuccess());
        map.put("measuredAt", last.getMeasuredAtMillis());
        map.put("note", "秒级发现 vs 人工翻日志的典型小时级——秒级只解决「发现」，定位与响应靠日志链路（traceId）与预案");
        return Result.ok(map);
    }
}

package com.example.evt.controller;

import com.example.evt.common.Result;
import lombok.Value;
import com.example.evt.event.MatrixModes;
import com.example.evt.service.EventLabService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 异常 × 事务矩阵实验接口：触发一种组合，返回「订单是否落库 /
 * 消费记录几条 / 异常归属」的行为证据。
 */
@Tag(name = "事件矩阵实验")
@RestController
@RequestMapping("/api/lab")
public class EventLabController {

    private static final Map<String, String> MODE_NOTES = new ConcurrentHashMap<>();

    static {
        MODE_NOTES.put(MatrixModes.SYNC_THROW, "无事务：异常传播给发布方（HTTP 500），订单与记录都已自动提交");
        MODE_NOTES.put(MatrixModes.TX_SYNC_THROW, "【坑】同步监听器在事务内抛异常：主事务回滚，订单与监听器自己的记录一起消失");
        MODE_NOTES.put(MatrixModes.AFTER_COMMIT, "提交后执行：异常影响不到已提交的订单");
        MODE_NOTES.put(MatrixModes.ASYNC, "异步：调用方立即返回，异常被 AsyncUncaughtExceptionHandler 吞掉（看后端日志）");
        MODE_NOTES.put(MatrixModes.ASYNC_AFTER_COMMIT, "提交后异步：事务安全 + 非阻塞");
        MODE_NOTES.put(MatrixModes.BEFORE_COMMIT_THROW, "【坑】提交前校验失败：事务回滚，订单与记录一起消失");
    }

    private final EventLabService labService;

    public EventLabController(EventLabService labService) {
        this.labService = labService;
    }

    @Operation(summary = "触发矩阵组合", description = "6 种组合见 MatrixModes；响应即行为证据")
    @PostMapping("/trigger/{mode}")
    public Result<TriggerResult> trigger(@PathVariable String mode) {
        boolean asyncMode = MatrixModes.ASYNC.equals(mode)
                || MatrixModes.ASYNC_AFTER_COMMIT.equals(mode);
        String orderNo = null;
        String httpResult;
        try {
            // SYNC_THROW 走无事务路径，其余走事务路径
            if (MatrixModes.SYNC_THROW.equals(mode)) {
                orderNo = labService.createWithoutTx(mode).getOrderNo();
            } else {
                orderNo = labService.createWithTx(mode).getOrderNo();
            }
            httpResult = "OK（无异常抛出）";
        } catch (Exception e) {
            // 同步异常传播到这里；事务路径的异常通常伴随回滚
            httpResult = "HTTP 500：" + e.getMessage();
        }
        EventLabService.LabOutcome outcome = labService.checkOutcome(mode, orderNo, asyncMode);
        return Result.ok(new TriggerResult(mode, httpResult, outcome,
                MODE_NOTES.getOrDefault(mode, "")));
    }

    @Value
    public static class TriggerResult {
        String mode;
        String httpResult;
        EventLabService.LabOutcome outcome;
        String note;
    }
}

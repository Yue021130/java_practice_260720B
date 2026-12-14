package com.example.lkp.controller;

import com.example.lkp.common.Result;
import com.example.lkp.entity.Stock;
import com.example.lkp.lock.StockDeductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 锁实验室接口：单扣三方式 + 并发实证 + ABA 演示。
 */
@Tag(name = "锁实验室")
@RestController
@RequestMapping("/api/stock")
public class StockController {

    private final StockDeductService deductService;

    public StockController(StockDeductService deductService) {
        this.deductService = deductService;
    }

    @Operation(summary = "当前库存")
    @GetMapping("/{id}")
    public Result<Stock> get(@PathVariable Long id) {
        return Result.ok(deductService.getStock(id));
    }

    @Operation(summary = "单扣 1 件：无锁（反面教材）")
    @PostMapping("/{id}/deduct-none")
    public Result<String> deductNone(@PathVariable Long id) {
        boolean ok = deductService.deductNone(id);
        return Result.ok(ok ? "扣减成功（无锁）" : "扣减失败：库存不足");
    }

    @Operation(summary = "单扣 1 件：乐观锁 + 限次退避重试（生产推荐）")
    @PostMapping("/{id}/deduct-optimistic")
    public Result<StockDeductService.DeductResult> deductOptimistic(@PathVariable Long id) {
        return Result.ok(deductService.deductOptimisticWithRetry(id));
    }

    @Operation(summary = "单扣 1 件：悲观锁 FOR UPDATE")
    @PostMapping("/{id}/deduct-pessimistic")
    public Result<String> deductPessimistic(@PathVariable Long id) {
        deductService.deductPessimistic(id);
        return Result.ok("扣减成功（悲观锁）");
    }

    @Operation(summary = "并发实证：N 线程各扣 1 件，对比三方式")
    @PostMapping("/deduct/concurrent")
    public Result<StockDeductService.ConcurrentResult> concurrent(
            @RequestParam(defaultValue = "NONE") String mode,
            @RequestParam(defaultValue = "50") int threads,
            @RequestParam(defaultValue = "1") Long stockId) {
        return Result.ok(deductService.concurrentDeduct(mode, threads, stockId));
    }

    @Operation(summary = "ABA 演示：版本号检出 A→B→A 的中间态变化")
    @PostMapping("/{id}/aba-demo")
    public Result<String> abaDemo(@PathVariable Long id) {
        return Result.ok(deductService.abaDemo(id));
    }
}

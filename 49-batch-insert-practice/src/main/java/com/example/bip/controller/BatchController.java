package com.example.bip.controller;

import com.example.bip.batch.BatchInsertService;
import com.example.bip.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 批量插入实测接口。
 */
@Tag(name = "批处理实验室")
@RestController
@RequestMapping("/api/batch")
public class BatchController {

    private final BatchInsertService batchService;

    public BatchController(BatchInsertService batchService) {
        this.batchService = batchService;
    }

    @Operation(summary = "LOOP 逐条插入（反面教材）")
    @PostMapping("/loop")
    public Result<BatchInsertService.ModeResult> loop(@RequestParam(defaultValue = "5000") int count) {
        return Result.ok(batchService.loopInsert(count));
    }

    @Operation(summary = "FOREACH 多值 INSERT")
    @PostMapping("/foreach")
    public Result<BatchInsertService.ModeResult> foreach(@RequestParam(defaultValue = "10000") int count,
                                                         @RequestParam(defaultValue = "500") int segmentSize) {
        return Result.ok(batchService.foreachInsert(count, segmentSize));
    }

    @Operation(summary = "JDBC BATCH（rewriteBatchedStatements=true 才有意义）")
    @PostMapping("/jdbc-batch")
    public Result<BatchInsertService.ModeResult> jdbcBatch(
            @RequestParam(defaultValue = "10000") int count,
            @RequestParam(defaultValue = "1000") int subBatchSize) {
        return Result.ok(batchService.jdbcBatchInsert(count, subBatchSize));
    }

    @Operation(summary = "三种方式顺序对比（自动 TRUNCATE 对齐环境）")
    @PostMapping("/benchmark")
    public Result<BatchInsertService.BenchStats> benchmark(
            @RequestParam(defaultValue = "10000") int count) {
        return Result.ok(batchService.benchmark(count));
    }

    @Operation(summary = "最近一次对比结果")
    @GetMapping("/stats")
    public Result<BatchInsertService.BenchStats> stats() {
        return Result.ok(batchService.stats());
    }
}

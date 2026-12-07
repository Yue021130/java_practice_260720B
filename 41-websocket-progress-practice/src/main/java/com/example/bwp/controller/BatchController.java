package com.example.bwp.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bwp.common.Result;
import com.example.bwp.dto.BatchSubmitDTO;
import com.example.bwp.dto.BatchTaskVO;
import com.example.bwp.progress.ProgressPushService;
import com.example.bwp.progress.ProgressSnapshot;
import com.example.bwp.service.BatchTaskService;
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
 * 批量任务接口：提交任务、查询实时进度快照、历史任务分页/详情。
 *
 * <p>实时进度走 WebSocket 推送，快照接口用于页面刷新后的进度恢复与断线补偿。</p>
 */
@Tag(name = "批量任务", description = "提交批量任务、进度快照查询、历史任务分页/详情")
@RestController
@RequestMapping("/api/batch")
public class BatchController {

    private final BatchTaskService batchTaskService;
    private final ProgressPushService progressPushService;

    public BatchController(BatchTaskService batchTaskService,
                           ProgressPushService progressPushService) {
        this.batchTaskService = batchTaskService;
        this.progressPushService = progressPushService;
    }

    @Operation(summary = "提交批量任务", description = "任务由引擎异步执行，返回 batchId 用于订阅进度与查询快照")
    @PostMapping("/submit")
    public Result<Long> submit(@Validated @RequestBody BatchSubmitDTO dto) {
        Long batchId = batchTaskService.submit(dto, StpUtil.getLoginIdAsString());
        return Result.ok(batchId);
    }

    @Operation(summary = "实时进度快照", description = "返回引擎内存中的进度快照；快照不存在或已过期时返回失败")
    @GetMapping("/{batchId}/snapshot")
    public Result<ProgressSnapshot> snapshot(@PathVariable("batchId") Long batchId) {
        ProgressSnapshot snapshot = progressPushService.getSnapshot(batchId);
        if (snapshot == null) {
            return Result.fail("批次不存在或已过期");
        }
        return Result.ok(snapshot);
    }

    @Operation(summary = "批量任务分页", description = "按状态（可选）筛选，按 id 倒序分页")
    @GetMapping("/page")
    public Result<Page<BatchTaskVO>> page(@RequestParam(defaultValue = "1") long current,
                                          @RequestParam(defaultValue = "10") long size,
                                          @RequestParam(required = false) String status) {
        return Result.ok(batchTaskService.page(current, size, status));
    }

    @Operation(summary = "批量任务详情", description = "查询落库的最终事实，任务不存在返回失败")
    @GetMapping("/{id}")
    public Result<BatchTaskVO> detail(@PathVariable("id") Long id) {
        return Result.ok(batchTaskService.detail(id));
    }
}

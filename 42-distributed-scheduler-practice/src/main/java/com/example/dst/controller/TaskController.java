package com.example.dst.controller;

import com.example.dst.common.Result;
import com.example.dst.dto.TaskUpdateCronDTO;
import com.example.dst.dto.TaskVO;
import com.example.dst.entity.TaskRunLog;
import com.example.dst.service.TaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Collections;
import java.util.Map;

/**
 * 任务调度管理接口。
 */
@Tag(name = "任务调度")
@RestController
@RequestMapping("/api/task")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @Operation(summary = "任务列表（含 cron/状态/执行次数）")
    @GetMapping("/list")
    public Result<List<TaskVO>> list() {
        return Result.ok(taskService.list());
    }

    @Operation(summary = "修改 cron（保存即生效，无需重启）")
    @PutMapping("/{taskName}/cron")
    public Result<String> updateCron(@PathVariable String taskName,
                                     @Validated @RequestBody TaskUpdateCronDTO dto) {
        taskService.updateCron(taskName, dto.getCronExpression());
        return Result.ok("已生效");
    }

    @Operation(summary = "启用/停用任务")
    @PutMapping("/{taskName}/enabled")
    public Result<String> updateEnabled(@PathVariable String taskName,
                                        @RequestParam boolean enabled) {
        taskService.updateEnabled(taskName, enabled);
        return Result.ok(enabled ? "已启用" : "已停用");
    }

    @Operation(summary = "执行历史分页")
    @GetMapping("/{taskName}/runs")
    public Result<com.baomidou.mybatisplus.core.metadata.IPage<TaskRunLog>> runLogs(
            @PathVariable String taskName,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(taskService.runLogs(taskName, current, size));
    }

    @Operation(summary = "立即执行一次（走抢锁流程）")
    @PostMapping("/{taskName}/run-now")
    public Result<String> runNow(@PathVariable String taskName) {
        taskService.runNow(taskName);
        return Result.ok("已触发");
    }

    @Operation(summary = "故障转移演练：模拟持锁实例崩溃（仅测试环境）")
    @PostMapping("/{taskName}/simulate-crash")
    public Result<String> simulateCrash(@PathVariable String taskName) {
        taskService.simulateCrash(taskName);
        return Result.ok("已模拟崩溃：锁将在 30s 租约到期后释放转移");
    }

    @Operation(summary = "本实例标识")
    @GetMapping("/instance")
    public Result<Map<String, String>> instance() {
        return Result.ok(java.util.Collections.singletonMap("instanceId", taskService.instanceId()));
    }
}

package com.example.tam.controller;

import com.example.tam.common.Result;
import com.example.tam.monitor.TaskMonitor;
import com.example.tam.monitor.TaskStats;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 任务监控接口：查询定时任务的执行统计（次数/成功率/耗时/连续失败）。
 */
@Tag(name = "任务监控", description = "定时任务执行统计：次数、成功率、耗时、连续失败")
@RestController
@RequestMapping("/api/monitor")
public class MonitorController {

    private final TaskMonitor taskMonitor;

    public MonitorController(TaskMonitor taskMonitor) {
        this.taskMonitor = taskMonitor;
    }

    @Operation(summary = "全部任务统计", description = "返回所有已被 TaskMonitor 记录的任务执行统计快照")
    @GetMapping("/tasks")
    public Result<Map<String, TaskStats>> tasks() {
        return Result.ok(taskMonitor.snapshot());
    }

    @Operation(summary = "单个任务统计", description = "按任务名查询执行统计，任务不存在时返回失败")
    @GetMapping("/tasks/{name}")
    public Result<TaskStats> task(@PathVariable("name") String name) {
        TaskStats stats = taskMonitor.snapshot().get(name);
        if (stats == null) {
            return Result.fail("任务不存在");
        }
        return Result.ok(stats);
    }
}

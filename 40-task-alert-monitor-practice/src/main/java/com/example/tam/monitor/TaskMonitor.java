package com.example.tam.monitor;

import com.example.tam.alert.AlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 定时任务执行监控：所有 @Scheduled 任务用 execute() 包装，
 * 自动统计执行次数、失败次数、耗时、连续失败。
 *
 * <p>显式包装（而非 AOP 注解）的理由：调用关系一目了然、零代理
 * 魔法、单元测试直接调方法即可；代价是任务作者要记得包装——
 * 代码评审红线。</p>
 *
 * <p>任务失败后通过 ObjectProvider 惰性通知 AlertService 做规则
 * 判定（避免构造器循环依赖，也让 TaskMonitor 单测不依赖告警链路）。</p>
 */
@Slf4j
@Component
public class TaskMonitor {

    private final Map<String, TaskStats> statsMap = new ConcurrentHashMap<>();
    private final ObjectProvider<AlertService> alertServiceProvider;

    public TaskMonitor(ObjectProvider<AlertService> alertServiceProvider) {
        this.alertServiceProvider = alertServiceProvider;
    }

    /**
     * 包装执行任务：统计 + 异常上抛 + 失败告警判定。
     * 任务异常会原样抛出（不影响 @Scheduled 下次触发），同时计为失败。
     */
    public void execute(String taskName, Runnable task) {
        TaskStats stats = statsMap.computeIfAbsent(taskName, TaskStats::new);
        long start = System.currentTimeMillis();
        boolean success = true;
        try {
            task.run();
        } catch (RuntimeException e) {
            success = false;
            log.error("任务 [{}] 执行失败：{}", taskName, e.getMessage(), e);
            throw e;
        } finally {
            stats.record(success, System.currentTimeMillis() - start);
        }
        // 失败后的告警规则判定（冷却与扇出在 AlertService 内）
        if (!success) {
            alertServiceProvider.ifAvailable(svc -> svc.onTaskFailed(taskName, stats));
        }
    }

    /** 全部任务统计的只读快照（防御性拷贝） */
    public Map<String, TaskStats> snapshot() {
        return statsMap.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().copy()));
    }
}

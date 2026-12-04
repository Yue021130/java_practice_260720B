package com.example.tam.monitor;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 单个任务的执行统计快照（线程安全）。
 *
 * <p>AtomicLong 保证多线程（调度线程写、HTTP 线程读）下计数不丢；
 * 派生指标（成功率/平均耗时）在读取时计算，不缓存，永远与原始计数一致。</p>
 */
public class TaskStats {

    private final String taskName;
    private final AtomicLong executions = new AtomicLong();
    private final AtomicLong failures = new AtomicLong();
    private final AtomicLong totalDurationMs = new AtomicLong();
    private final AtomicLong consecutiveFailures = new AtomicLong();
    private volatile LocalDateTime lastExecutedAt;
    private volatile long lastDurationMs;

    public TaskStats(String taskName) {
        this.taskName = taskName;
    }

    /** 记录一次执行（TaskMonitor 调用） */
    public void record(boolean success, long durationMs) {
        executions.incrementAndGet();
        totalDurationMs.addAndGet(durationMs);
        lastDurationMs = durationMs;
        lastExecutedAt = LocalDateTime.now();
        if (success) {
            consecutiveFailures.set(0);
        } else {
            consecutiveFailures.incrementAndGet();
        }
        if (!success) {
            failures.incrementAndGet();
        }
    }

    public String getTaskName() {
        return taskName;
    }

    public long getExecutions() {
        return executions.get();
    }

    public long getFailures() {
        return failures.get();
    }

    public long getTotalDurationMs() {
        return totalDurationMs.get();
    }

    public long getConsecutiveFailures() {
        return consecutiveFailures.get();
    }

    public LocalDateTime getLastExecutedAt() {
        return lastExecutedAt;
    }

    public long getLastDurationMs() {
        return lastDurationMs;
    }

    /** 0~1；无执行记录时返回 1（没有失败证据不报警） */
    public double getSuccessRate() {
        long total = executions.get();
        return total == 0 ? 1.0 : (double) (total - failures.get()) / total;
    }

    public long getAvgDurationMs() {
        long total = executions.get();
        return total == 0 ? 0 : totalDurationMs.get() / total;
    }

    /** 防御性拷贝（快照导出给前端时用） */
    public TaskStats copy() {
        TaskStats copy = new TaskStats(taskName);
        copy.executions.set(executions.get());
        copy.failures.set(failures.get());
        copy.totalDurationMs.set(totalDurationMs.get());
        copy.consecutiveFailures.set(consecutiveFailures.get());
        copy.lastExecutedAt = lastExecutedAt;
        copy.lastDurationMs = lastDurationMs;
        return copy;
    }
}

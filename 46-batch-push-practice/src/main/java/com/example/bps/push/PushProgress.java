package com.example.bps.push;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 推送进度追踪：内存态计数器，前端轮询展示。
 * （单机演示；集群部署换 Redis，见八股。）
 */
@Slf4j
@Component
public class PushProgress {

    private volatile String taskId;
    private final AtomicLong total = new AtomicLong();
    private final AtomicLong pushed = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final AtomicLong peakMemoryMb = new AtomicLong();
    private volatile long startTime;
    private volatile boolean running;

    public void begin(String taskId, long total) {
        this.taskId = taskId;
        this.total.set(total);
        this.pushed.set(0);
        this.failed.set(0);
        this.peakMemoryMb.set(0);
        this.startTime = System.currentTimeMillis();
        this.running = true;
        log.info("推送任务 [{}] 开始：共 {} 条", taskId, total);
    }

    public void markPushed(long count) {
        pushed.addAndGet(count);
    }

    public void markFailed(long count) {
        failed.addAndGet(count);
    }

    public void recordMemory(double mb) {
        peakMemoryMb.updateAndGet(cur -> Math.max(cur, (long) mb));
    }

    public void finish() {
        this.running = false;
        log.info("推送任务 [{}] 结束：成功 {}，失败 {}，耗时 {}ms",
                taskId, pushed.get(), failed.get(), System.currentTimeMillis() - startTime);
    }

    public Snapshot snapshot() {
        long done = pushed.get() + failed.get();
        return new Snapshot(taskId, total.get(), pushed.get(), failed.get(),
                total.get() == 0 ? 0 : (int) (done * 100 / total.get()),
                running, System.currentTimeMillis() - startTime, peakMemoryMb.get());
    }

    @lombok.Value
    public static class Snapshot {
        String taskId;
        long total;
        long pushed;
        long failed;
        int percent;
        boolean running;
        long costMs;
        long peakMemoryMb;
    }
}

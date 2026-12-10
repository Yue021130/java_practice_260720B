package com.example.exp.export;

/**
 * 内存观测器：导出前后采样 JVM 内存，计算峰值增量。
 *
 * <p>实现用 Runtime.freeMemory/totalMemory 采样，轻量但有局限：
 * GC 时机会影响读数（峰值可能被提前回收掩盖）。生产应换
 * MemoryMXBean 的 usage threshold 或 Micrometer 指标——
 * 本章用它做「三方式对比」的直观演示，绝对值看趋势不看个位数。</p>
 */
public class MemoryObserver {

    private long baselineUsed;
    private long peakUsed;

    /** 标记开始：记录基线并强制采样一次当前用量 */
    public void mark() {
        System.gc(); // 尽力统一起点（演示目的；生产禁止主动 gc）
        this.baselineUsed = used();
        this.peakUsed = baselineUsed;
    }

    /** 导出过程中周期性采样（每批数据后调用一次） */
    public void sample() {
        long used = used();
        if (used > peakUsed) {
            peakUsed = used;
        }
    }

    /** 相对基线的峰值增量（MB） */
    public double peakDeltaMb() {
        return (peakUsed - baselineUsed) / 1024.0 / 1024.0;
    }

    private static long used() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }
}

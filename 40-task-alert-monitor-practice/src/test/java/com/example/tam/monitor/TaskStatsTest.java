package com.example.tam.monitor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 任务统计单测：计数、派生指标、快照隔离。
 */
class TaskStatsTest {

    @Test
    @DisplayName("成功/失败计数与成功率、平均耗时")
    void metrics() {
        TaskStats stats = new TaskStats("demo");
        stats.record(true, 100);
        stats.record(true, 300);
        stats.record(false, 200);

        assertEquals(3, stats.getExecutions());
        assertEquals(1, stats.getFailures());
        assertEquals(200, stats.getAvgDurationMs(), "平均耗时 = 总耗时/次数");
        assertEquals(2.0 / 3, stats.getSuccessRate(), 0.001);
        assertEquals(1, stats.getConsecutiveFailures());
        assertEquals(200, stats.getLastDurationMs());
        assertNotNull(stats.getLastExecutedAt());
    }

    @Test
    @DisplayName("成功后连续失败清零；无记录时成功率按 1 处理")
    void consecutiveReset() {
        TaskStats stats = new TaskStats("demo");
        stats.record(false, 10);
        stats.record(false, 10);
        assertEquals(2, stats.getConsecutiveFailures());
        stats.record(true, 10);
        assertEquals(0, stats.getConsecutiveFailures(), "成功后连续失败必须清零");

        TaskStats empty = new TaskStats("empty");
        assertEquals(1.0, empty.getSuccessRate(), "无样本不报警");
        assertEquals(0, empty.getAvgDurationMs());
    }

    @Test
    @DisplayName("快照拷贝与原对象互不影响")
    void snapshotIsolation() {
        TaskStats stats = new TaskStats("demo");
        stats.record(true, 50);
        TaskStats copy = stats.copy();
        stats.record(false, 50);

        assertEquals(1, copy.getExecutions());
        assertEquals(0, copy.getFailures());
        assertEquals(2, stats.getExecutions());
    }
}

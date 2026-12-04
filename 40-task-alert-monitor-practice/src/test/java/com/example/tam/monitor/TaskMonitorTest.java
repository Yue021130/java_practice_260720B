package com.example.tam.monitor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * TaskMonitor 单测：成功/异常两路径统计、异常原样上抛。
 */
class TaskMonitorTest {

    /** 无告警链路的空 Provider */
    @SuppressWarnings("unchecked")
    private static org.springframework.beans.factory.ObjectProvider<com.example.tam.alert.AlertService> noAlert() {
        return mock(org.springframework.beans.factory.ObjectProvider.class);
    }

    @Test
    @DisplayName("任务成功：计数与快照正确")
    void successPath() {
        TaskMonitor monitor = new TaskMonitor(noAlert());
        monitor.execute("jobA", () -> { });
        monitor.execute("jobA", () -> { });

        assertEquals(2, monitor.snapshot().get("jobA").getExecutions());
        assertEquals(1.0, monitor.snapshot().get("jobA").getSuccessRate());
    }

    @Test
    @DisplayName("任务抛异常：计为失败且异常原样上抛（不影响下次调度）")
    void failurePath() {
        TaskMonitor monitor = new TaskMonitor(noAlert());
        RuntimeException boom = new RuntimeException("下游超时");

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> monitor.execute("jobB", () -> { throw boom; }));
        assertSame(boom, thrown);

        TaskStats stats = monitor.snapshot().get("jobB");
        assertEquals(1, stats.getExecutions());
        assertEquals(1, stats.getFailures());
        assertEquals(1, stats.getConsecutiveFailures());
    }
}

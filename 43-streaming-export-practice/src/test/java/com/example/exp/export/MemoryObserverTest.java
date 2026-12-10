package com.example.exp.export;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 内存观测器单测：基线、采样、峰值增量。
 */
class MemoryObserverTest {

    @Test
    @DisplayName("分配内存后峰值增量上升")
    void peakGrows() {
        MemoryObserver observer = new MemoryObserver();
        observer.mark();
        assertEquals(0, observer.peakDeltaMb(), 0.0001, "刚标记时增量为 0");

        // 分配约 4MB 并触发采样
        byte[][] blocks = new byte[4][];
        for (int i = 0; i < 4; i++) {
            blocks[i] = new byte[1_000_000];
            blocks[i][0] = 1; // 防止编译器优化
        }
        observer.sample();

        assertTrue(observer.peakDeltaMb() >= 1.0,
                "分配 4MB 后峰值增量应至少 1MB，实际 " + observer.peakDeltaMb());
    }
}

package com.example.bwp.progress;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 进度快照单测：percent 防除零、阶段与条目流转、快照隔离。
 */
class ProgressSnapshotTest {

    @Test
    @DisplayName("percent 按 processed/total 计算，total=0 不炸")
    void percent() {
        ProgressSnapshot zero = new ProgressSnapshot(1L, 0);
        assertEquals(0, zero.getPercent());

        ProgressSnapshot snapshot = new ProgressSnapshot(2L, 4);
        assertEquals(0, snapshot.getPercent());
        snapshot.markItem(false, "ok");
        snapshot.markItem(false, "ok");
        assertEquals(50, snapshot.getPercent());
        snapshot.markItem(true, "fail");
        snapshot.markItem(false, "ok");
        assertEquals(100, snapshot.getPercent());
        assertEquals(3, snapshot.getSuccess());
        assertEquals(1, snapshot.getFailed());
    }

    @Test
    @DisplayName("初始为 VALIDATING 阶段；markStage/DONE 流转正确")
    void stageFlow() {
        ProgressSnapshot snapshot = new ProgressSnapshot(1L, 10);
        assertEquals(BatchStage.VALIDATING, snapshot.getStage());

        snapshot.markStage(BatchStage.PROCESSING, "开始处理");
        assertEquals(BatchStage.PROCESSING, snapshot.getStage());
        assertFalse(snapshot.isFinished());

        snapshot.markStage(BatchStage.DONE, "完成");
        assertTrue(snapshot.isFinished());
    }

    @Test
    @DisplayName("copy 与原对象互不影响")
    void copyIsolation() {
        ProgressSnapshot snapshot = new ProgressSnapshot(1L, 10);
        snapshot.markItem(false, "ok");
        ProgressSnapshot copy = snapshot.copy();
        snapshot.markItem(false, "ok");

        assertEquals(1, copy.getProcessed());
        assertEquals(2, snapshot.getProcessed());
    }
}

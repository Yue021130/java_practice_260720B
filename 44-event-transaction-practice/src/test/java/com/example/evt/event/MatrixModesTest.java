package com.example.evt.event;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 矩阵模式常量单测：6 组合齐全且不重复（矩阵演示的完整性依赖它们）。
 */
class MatrixModesTest {

    @Test
    @DisplayName("6 种组合齐全且互不相同")
    void allModesPresent() {
        Set<String> modes = new HashSet<>(Arrays.asList(
                MatrixModes.SYNC_THROW,
                MatrixModes.TX_SYNC_THROW,
                MatrixModes.AFTER_COMMIT,
                MatrixModes.ASYNC,
                MatrixModes.ASYNC_AFTER_COMMIT,
                MatrixModes.BEFORE_COMMIT_THROW));
        assertEquals(6, modes.size(), "6 组合必须互不重复");
    }

    @Test
    @DisplayName("两个「坑」模式的语义注释在位（防重构丢失教学点）")
    void pitfallModes() {
        // TX_SYNC_THROW 与 BEFORE_COMMIT_THROW 是本章主角与第二坑，
        // 命名必须保留 THROW 语义（文档与前端都引用）
        assertTrue(MatrixModes.TX_SYNC_THROW.contains("THROW"));
        assertTrue(MatrixModes.BEFORE_COMMIT_THROW.contains("THROW"));
    }
}

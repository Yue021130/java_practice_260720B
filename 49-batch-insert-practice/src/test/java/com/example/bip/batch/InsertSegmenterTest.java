package com.example.bip.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 批次切分单测。
 */
class InsertSegmenterTest {

    @Test
    @DisplayName("整除：均匀分段")
    void exact() {
        assertEquals(java.util.Arrays.asList(500, 500, 500),
                InsertSegmenter.segment(1500, 500));
    }

    @Test
    @DisplayName("余数：末段截断")
    void remainder() {
        assertEquals(java.util.Arrays.asList(500, 500, 100),
                InsertSegmenter.segment(1100, 500));
    }

    @Test
    @DisplayName("不足一段：单段")
    void lessThanSegment() {
        assertEquals(java.util.Arrays.asList(300), InsertSegmenter.segment(300, 500));
    }

    @Test
    @DisplayName("段数计算与非法参数")
    void countAndValidation() {
        assertEquals(3, InsertSegmenter.segmentCount(1500, 500));
        assertEquals(2, InsertSegmenter.segmentCount(1001, 1000));
        assertThrows(IllegalArgumentException.class, () -> InsertSegmenter.segment(0, 100));
        assertThrows(IllegalArgumentException.class, () -> InsertSegmenter.segment(100, 0));
    }
}

package com.example.bip.batch;

import java.util.ArrayList;
import java.util.List;

/**
 * 批次切分纯函数：把 count 条切成每段 segmentSize 的若干段。
 *
 * <p>foreachInsert 用它把 5 万条切成 100 段 500 条的 INSERT——
 * 单 SQL 有 max_allowed_packet 上限（默认 4MB/16MB/64MB），
 * 段大小按「行宽 × 段条数 < 上限的 1/2」估算，留余量。</p>
 */
public final class InsertSegmenter {

    private InsertSegmenter() {
    }

    /**
     * @return 每段的条数列表（最后一段可能是余数）
     */
    public static List<Integer> segment(int count, int segmentSize) {
        if (count <= 0 || segmentSize <= 0) {
            throw new IllegalArgumentException("count 与 segmentSize 必须为正");
        }
        List<Integer> segments = new ArrayList<>((count + segmentSize - 1) / segmentSize);
        int remaining = count;
        while (remaining > 0) {
            int n = Math.min(segmentSize, remaining);
            segments.add(n);
            remaining -= n;
        }
        return segments;
    }

    /** 段数 */
    public static int segmentCount(int count, int segmentSize) {
        return segment(count, segmentSize).size();
    }
}

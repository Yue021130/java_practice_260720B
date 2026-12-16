package com.example.bps.push;

import lombok.Value;

/**
 * 分片计划：把 [minId, maxId] 按片大小切成若干范围片。
 *
 * <p>范围分片（WHERE id >= ? AND id < ?）对比数量分片
 * （LIMIT n OFFSET m）：范围分片走主键范围扫描，不存在深分页
 * 越翻越慢的问题（呼应 43 章），且片与片之间天然无重叠无遗漏。</p>
 */
public final class ShardPlanner {

    private ShardPlanner() {
    }

    @Value
    public static class Shard {
        long fromId;
        long toId;
        int index;
        int total;
    }

    /**
     * 切分 [minId, maxId]。
     *
     * @param minId      起始 id（含）
     * @param maxId      结束 id（含）
     * @param shardSize  每片大小（按 id 跨度计）
     */
    public static java.util.List<Shard> plan(long minId, long maxId, long shardSize) {
        if (minId > maxId) {
            throw new IllegalArgumentException("minId 不能大于 maxId");
        }
        if (shardSize <= 0) {
            throw new IllegalArgumentException("片大小必须为正");
        }
        java.util.List<Shard> shards = new java.util.ArrayList<>();
        long total = (maxId - minId + 1 + shardSize - 1) / shardSize;
        long cursor = minId;
        int index = 0;
        while (cursor <= maxId) {
            long to = Math.min(cursor + shardSize - 1, maxId);
            shards.add(new Shard(cursor, to, index++, (int) total));
            cursor = to + 1;
        }
        return shards;
    }
}

package com.example.bps.push;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 分片计划单测：边界、无重叠无遗漏。
 */
class ShardPlannerTest {

    @Test
    @DisplayName("整除区间：片数与边界正确")
    void exactDivision() {
        List<ShardPlanner.Shard> shards = ShardPlanner.plan(1, 10, 5);
        assertEquals(2, shards.size());
        assertEquals(1, shards.get(0).getFromId());
        assertEquals(5, shards.get(0).getToId());
        assertEquals(6, shards.get(1).getFromId());
        assertEquals(10, shards.get(1).getToId());
        assertEquals(2, shards.get(0).getTotal());
    }

    @Test
    @DisplayName("不整除：末片截断到 maxId")
    void remainderShard() {
        List<ShardPlanner.Shard> shards = ShardPlanner.plan(1, 10, 3);
        assertEquals(4, shards.size());
        ShardPlanner.Shard last = shards.get(3);
        assertEquals(10, last.getFromId());
        assertEquals(10, last.getToId());
    }

    @Test
    @DisplayName("单条区间：恰好一片")
    void singleRow() {
        List<ShardPlanner.Shard> shards = ShardPlanner.plan(7, 7, 1000);
        assertEquals(1, shards.size());
        assertEquals(7, shards.get(0).getFromId());
        assertEquals(7, shards.get(0).getToId());
    }

    @Test
    @DisplayName("片与片连续无缝隙：上一片 toId + 1 = 下一片 fromId")
    void noGapNoOverlap() {
        List<ShardPlanner.Shard> shards = ShardPlanner.plan(100, 999, 100);
        for (int i = 1; i < shards.size(); i++) {
            assertEquals(shards.get(i - 1).getToId() + 1, shards.get(i).getFromId(),
                    "片 " + i + " 与上一片必须无缝衔接");
        }
        assertEquals(100, shards.get(0).getFromId());
        assertEquals(999, shards.get(shards.size() - 1).getToId());
    }

    @Test
    @DisplayName("非法参数：minId>maxId 或片大小非正 抛异常")
    void invalidArgs() {
        assertThrows(IllegalArgumentException.class, () -> ShardPlanner.plan(10, 1, 5));
        assertThrows(IllegalArgumentException.class, () -> ShardPlanner.plan(1, 10, 0));
    }
}

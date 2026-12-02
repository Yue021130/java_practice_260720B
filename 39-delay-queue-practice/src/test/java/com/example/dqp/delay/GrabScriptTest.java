package com.example.dqp.delay;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lua 抢单脚本单测：脚本结构决定原子语义，改动脚本必须同步本测试。
 * 不依赖 Redis——校验脚本对象与 Lua 源码的关键结构。
 */
class GrabScriptTest {

    @Test
    @DisplayName("抢单脚本存在且返回类型为 List")
    void scriptShape() {
        DefaultRedisScript<List> script =
                new DefaultRedisScript<>(RedisDelayQueue.GRAB_LUA, List.class);
        assertNotNull(script.getSha1(), "脚本应生成 SHA1（Redis 端缓存执行）");
        assertNotNull(script.getResultType());
    }

    @Test
    @DisplayName("脚本包含原子三要素：按 score 查到期、ZREM、只保留删成功的")
    void atomicSemantics() {
        String lua = RedisDelayQueue.GRAB_LUA;
        assertTrue(lua.contains("ZRANGEBYSCORE"), "第一步：查出到期集合");
        assertTrue(lua.contains("ZREM"), "第二步：原子删除（抢单）");
        assertTrue(lua.contains("== 1"), "第三步：只有删成功的才处理——防重复消费的核心");
        assertTrue(lua.contains("KEYS[1]") && lua.contains("ARGV[1]") && lua.contains("ARGV[2]"));
    }

    @Test
    @DisplayName("队列 key 统一常量在 delay:order")
    void queueKey() {
        assertEquals("delay:order", RedisDelayQueue.QUEUE_KEY);
    }
}

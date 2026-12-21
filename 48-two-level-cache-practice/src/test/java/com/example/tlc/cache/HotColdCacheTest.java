package com.example.tlc.cache;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 热冷分层语义单测：L1 回填/命中、L1 只删、Redis 交互。
 */
class HotColdCacheTest {

    private RedisTemplate<String, Object> redisTemplate;
    private ValueOperations<String, Object> valueOps;
    private HotColdCache cache;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(RedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        cache = new HotColdCache("product", redisTemplate, 600);
    }

    @Test
    @DisplayName("L1 miss → Redis 命中回填 → 下次走 L1（数据变热）")
    void backfillOnL2Hit() {
        when(valueOps.get("product::1")).thenReturn("hot-value");

        assertEquals("hot-value", cache.get("1", String.class));
        assertEquals("hot-value", cache.get("1", String.class), "回填后第二次必须走 L1");
        // 第二次不再碰 Redis
        verify(valueOps, times(1)).get(anyString());
    }

    @Test
    @DisplayName("两级都 miss：返回 null")
    void bothMiss() {
        when(valueOps.get(anyString())).thenReturn(null);
        assertNull(cache.get("404", Object.class));
    }

    @Test
    @DisplayName("evictL1Only 只清本地不动 Redis（收广播场景）：下次读回源 L2 再回填")
    void evictL1OnlySkipsRedis() {
        when(valueOps.get("product::9")).thenReturn("v");
        cache.get("9", String.class);          // 首次：L2 命中回填 L1
        cache.evictL1Only("9");                 // 收广播：只清 L1
        verify(redisTemplate, never()).delete(anyString());

        String again = cache.get("9", String.class); // L1 已清 → 再次回源 L2
        assertEquals("v", again);
        verify(valueOps, times(2)).get("product::9");
    }

    @Test
    @DisplayName("evictLocal 两级都清")
    void evictLocalClearsBoth() {
        cache.put("7", "v");
        cache.evictLocal("7");
        verify(redisTemplate).delete("product::7");
        assertNull(cache.get("7", Object.class));
    }

    @Test
    @DisplayName("写路径 TTL 在 [base, base+10%) 抖动防雪崩")
    void putTtlJitter() {
        cache.put("1", "v");
        org.mockito.ArgumentCaptor<Long> ttl = org.mockito.ArgumentCaptor.forClass(Long.class);
        verify(valueOps).set(eq("product::1"), eq("v"), ttl.capture(), eq(java.util.concurrent.TimeUnit.SECONDS));
        assertTrue(ttl.getValue() >= 600 && ttl.getValue() < 660, "TTL 应落在 [600,660)，实际 " + ttl.getValue());
    }
}

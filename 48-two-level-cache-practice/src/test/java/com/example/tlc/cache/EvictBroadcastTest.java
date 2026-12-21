package com.example.tlc.cache;

import com.example.tlc.mapper.ProductMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 失效广播单测：写路径发布消息、预热加载。
 */
class EvictBroadcastTest {

    private RedisTemplate<String, Object> redisTemplate;
    private CacheManager cacheManager;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(RedisTemplate.class);
        when(redisTemplate.opsForValue()).thenReturn(mock(org.springframework.data.redis.core.ValueOperations.class));
        RedisMessageListenerContainer container = mock(RedisMessageListenerContainer.class);
        cacheManager = new CacheManager(redisTemplate, container, mock(ProductMapper.class));
    }

    @Test
    @DisplayName("evictWithBroadcast：删本地+Redis 后发布广播（消息格式 cacheName:key）")
    void publishOnEvict() {
        cacheManager.evictWithBroadcast("product", "42");

        verify(redisTemplate).convertAndSend(eq(HotColdCache.EVICT_CHANNEL), eq("product:42"));
        assertEquals(1, cacheManager.getEvictPublished());
    }

    @Test
    @DisplayName("broadcastOnly 只发广播不动缓存（演示专用）")
    void broadcastOnly() {
        cacheManager.broadcastOnly("product", "7");
        verify(redisTemplate).convertAndSend(eq(HotColdCache.EVICT_CHANNEL), eq("product:7"));
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    @DisplayName("预热：loader 逐个加载，空值跳过，计数正确")
    void warmupLoadsTopN() {
        java.util.List<Long> ids = java.util.Arrays.asList(1L, 2L, 3L);
        int loaded = cacheManager.warmup("product", ids,
                id -> id == 2 ? null : "value-" + id); // 2 号加载失败

        assertEquals(2, loaded, "空值跳过，成功 2 条");
        HotColdCache cache = cacheManager.getOrCreate("product");
        assertEquals("value-1", cache.get("1", String.class));
        assertNull(cache.get("2", String.class));
    }

    @Test
    @DisplayName("广播消息格式解析：cacheName:key 冒号切分")
    void payloadFormat() {
        String payload = "product:123";
        int idx = payload.indexOf(':');
        assertEquals("product", payload.substring(0, idx));
        assertEquals("123", payload.substring(idx + 1));
    }
}

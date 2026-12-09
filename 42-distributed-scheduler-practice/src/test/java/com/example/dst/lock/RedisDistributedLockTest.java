package com.example.dst.lock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Redis 分布式锁单测：mock Redis 操作，验证抢锁/等待/释放三路径。
 */
class RedisDistributedLockTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private RedisDistributedLock lock;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        lock = new RedisDistributedLock(redisTemplate);
    }

    @Test
    @DisplayName("SET NX 成功：立即拿到锁")
    void acquire() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(true);
        assertTrue(lock.tryLock("k", "v", 0, 30_000));
    }

    @Test
    @DisplayName("被占用 + waitMs=0：立即返回 false（不空等）")
    void busyNoWait() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(false);
        assertFalse(lock.tryLock("k", "v", 0, 30_000));
    }

    @Test
    @DisplayName("被占用后等待：期间锁释放则抢到")
    void acquireAfterSpin() {
        AtomicInteger attempts = new AtomicInteger();
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any()))
                .thenAnswer(inv -> attempts.incrementAndGet() >= 3);
        assertTrue(lock.tryLock("k", "v", 5_000, 30_000), "第 3 次尝试应成功");
        assertTrue(attempts.get() >= 3);
    }

    @Test
    @DisplayName("等待超时：一直占有时返回 false")
    void spinTimeout() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(false);
        long start = System.currentTimeMillis();
        assertFalse(lock.tryLock("k", "v", 300, 30_000));
        assertTrue(System.currentTimeMillis() - start >= 250, "应至少等待约 300ms");
    }

    @Test
    @DisplayName("释放锁走 Lua 脚本（校验 value 原子删除）")
    void unlockExecutesScript() {
        lock.unlock("k", "v");
        verify(redisTemplate).execute(any(), eq(java.util.Collections.singletonList("k")), eq("v"));
    }

    @Test
    @DisplayName("释放锁脚本执行异常被吞掉：租约到期兜底，不阻断业务")
    void unlockExceptionSwallowed() {
        when(redisTemplate.execute(any(), anyList(), any(String.class)))
                .thenThrow(new RuntimeException("redis 挂了"));
        assertDoesNotThrow(() -> lock.unlock("k", "v"));
    }
}

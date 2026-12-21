package com.example.tlc.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.concurrent.TimeUnit;

/**
 * 热冷二级缓存：L1 Caffeine（热数据）+ L2 Redis（冷数据）。
 *
 * <p>本章招牌——「热数据本地、冷数据 Redis」不是代码写死的分层，
 * 而是 Caffeine 淘汰机制的<strong>自然结果</strong>：</p>
 * <ul>
 *   <li>首次访问：L1 miss → 查 Redis → 回填 L1（数据开始变热）；</li>
 *   <li>高频访问：L1 反复命中，数据保持热态；</li>
 *   <li>低频访问：expireAfterAccess 到期 / TinyLFU 容量淘汰 →
 *   数据从 L1 自然消失，只剩 Redis（变冷）——容量压力总由 L1 兜，
 *   本地内存永不随数据总量增长。</li>
 * </ul>
 *
 * <p>对比 33 章教学版：L1 固定短 TTL 双写；本章用 maximumSize +
 * expireAfterAccess + recordStats，把「谁该留在本地」交给
 * TinyLFU 的频次裁决。</p>
 */
@Slf4j
public class HotColdCache {

    public static final String EVICT_CHANNEL = "cache:evict";

    private final String name;
    private final Cache<String, Object> l1;
    private final RedisTemplate<String, Object> redisTemplate;
    private final long l2TtlSeconds;

    public HotColdCache(String name, RedisTemplate<String, Object> redisTemplate, long l2TtlSeconds) {
        this.name = name;
        this.redisTemplate = redisTemplate;
        this.l2TtlSeconds = l2TtlSeconds;
        this.l1 = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterAccess(10, TimeUnit.MINUTES)
                .recordStats()   // 命中率观测的前提
                .build();
    }

    public String getName() {
        return name;
    }

    /** 读：L1 → L2（回填 L1 = 变热） */
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type) {
        Object value = l1.getIfPresent(key);
        if (value != null) {
            return (T) value;
        }
        value = redisTemplate.opsForValue().get(redisKey(key));
        if (value != null) {
            l1.put(key, value);  // 回填：冷数据被访问后升热
            return (T) value;
        }
        return null;
    }

    /** 写：两级都写（TTL 加抖动防雪崩） */
    public void put(String key, Object value) {
        l1.put(key, value);
        long jitter = (long) (Math.random() * l2TtlSeconds / 10);
        redisTemplate.opsForValue().set(redisKey(key), value, l2TtlSeconds + jitter, TimeUnit.SECONDS);
    }

    /** 删：本实例 L1 + Redis（广播由调用方/CacheManager 发） */
    public void evictLocal(String key) {
        l1.invalidate(key);
        redisTemplate.delete(redisKey(key));
    }

    /** 只删本实例 L1（收到失效广播时调用——不动 Redis） */
    public void evictL1Only(String key) {
        l1.invalidate(key);
    }

    public long l1HitRate() {
        return (long) (l1.stats().hitRate() * 100);
    }

    public long l1Size() {
        return l1.estimatedSize();
    }

    private String redisKey(String key) {
        return name + "::" + key;
    }
}

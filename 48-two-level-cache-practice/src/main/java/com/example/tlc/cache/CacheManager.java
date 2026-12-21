package com.example.tlc.cache;

import com.example.tlc.entity.Product;
import com.example.tlc.mapper.ProductMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * 缓存管理器：持有各 cacheName 的 HotColdCache，编排写路径的
 * 「DB 更新 → 本地失效 → Redis 失效 → 失效广播」四步。
 *
 * <p>多实例一致性（33 章缺失，本章补上）：写操作在删完自己的
 * L1 和 Redis 后，通过 Redis pub/sub 广播失效消息，其他实例
 * 收到后删除自己的 L1——本地缓存不再读到脏数据。</p>
 *
 * <p>可靠性边界：pub/sub 不保证送达（订阅者断线期间的消息丢失），
 * 所以广播是<strong>优化而非保证</strong>——L1 的 expireAfterAccess
 * 与 L2 的 TTL 抖动兜底，广播把不一致窗口从分钟级压到毫秒级。</p>
 */
@Slf4j
@Component
public class CacheManager {

    private final RedisTemplate<String, Object> redisTemplate;
    private final RedisMessageListenerContainer listenerContainer;
    private final ProductMapper productMapper;

    private final Map<String, HotColdCache> caches = new ConcurrentHashMap<>();
    private final AtomicLong evictPublished = new AtomicLong();
    private final AtomicLong evictReceived = new AtomicLong();

    public CacheManager(RedisTemplate<String, Object> redisTemplate,
                        RedisMessageListenerContainer listenerContainer,
                        ProductMapper productMapper) {
        this.redisTemplate = redisTemplate;
        this.listenerContainer = listenerContainer;
        this.productMapper = productMapper;
    }

    @PostConstruct
    public void init() {
        getOrCreate("product");
        // 订阅失效广播：收到其他实例的失效消息后删本实例 L1（不动 Redis）
        listenerContainer.addMessageListener((message, pattern) -> {
            String payload = message.toString();
            int idx = payload.indexOf(':');
            if (idx > 0) {
                String cacheName = payload.substring(0, idx);
                String key = payload.substring(idx + 1);
                HotColdCache cache = caches.get(cacheName);
                if (cache != null) {
                    cache.evictL1Only(key);
                    evictReceived.incrementAndGet();
                    log.info("收到失效广播：{}::{}，本实例 L1 已清理", cacheName, key);
                }
            }
        }, new ChannelTopic(HotColdCache.EVICT_CHANNEL));
    }

    public HotColdCache getOrCreate(String cacheName) {
        return caches.computeIfAbsent(cacheName,
                n -> new HotColdCache(n, redisTemplate, 600));
    }

    /**
     * 写路径模板：DB 更新由调用方完成后调用本方法完成缓存侧四步。
     * 返回前缓存与库一致（本实例强一致，其他实例毫秒级收敛）。
     */
    public void evictWithBroadcast(String cacheName, String key) {
        HotColdCache cache = getOrCreate(cacheName);
        cache.evictLocal(key);  // ① 本实例 L1 ② Redis
        redisTemplate.convertAndSend(HotColdCache.EVICT_CHANNEL, cacheName + ":" + key);
        evictPublished.incrementAndGet();
    }

    /** 只发广播不动缓存（广播演示专用） */
    public void broadcastOnly(String cacheName, String key) {
        redisTemplate.convertAndSend(HotColdCache.EVICT_CHANNEL, cacheName + ":" + key);
        evictPublished.incrementAndGet();
    }

    /** 预热：把指定商品加载进 L1（手动触发，大促前/重启后） */
    public int warmup(String cacheName, List<Long> ids, Function<Long, ?> loader) {
        HotColdCache cache = getOrCreate(cacheName);
        int loaded = 0;
        for (Long id : ids) {
            Object value = loader.apply(id);
            if (value != null) {
                cache.put(String.valueOf(id), value);
                loaded++;
            }
        }
        log.info("预热完成：{} 缓存加载 {} 条", cacheName, loaded);
        return loaded;
    }

    public Map<String, HotColdCache> caches() {
        return caches;
    }

    public long getEvictPublished() {
        return evictPublished.get();
    }

    public long getEvictReceived() {
        return evictReceived.get();
    }

    @PreDestroy
    public void shutdown() {
        listenerContainer.stop();
    }
}

package com.example.dst.lock;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

/**
 * Redis 分布式锁：SET key value NX EX lease + Lua 校验释放。
 *
 * <p>三要素逐条落实（八股）：</p>
 * <ol>
 *   <li>互斥：SET NX 原子，只有一个客户端能置 key；</li>
 *   <li>防死锁：EX lease 固定租约，持锁者崩溃后 key 自动过期，
 *   其他实例到期可抢——故障转移不靠心跳靠租约；</li>
 *   <li>防误删：value=持有者 UUID，释放时 Lua 校验「get==value 才 del」，
 *   防止「自己的锁已过期、删了别人的锁」。</li>
 * </ol>
 *
 * <p>与 Redisson 看门狗的取舍：固定租约简单、行为可预期，
 * 但任务执行时间必须 &lt; lease，否则会被别的实例抢走重复执行——
 * 长任务要么拆分，要么换 Redisson（加锁线程后台续租）。
 * 定时任务场景执行通常短，固定租约够用。</p>
 */
@Slf4j
@Component
public class RedisDistributedLock implements DistributedLock {

    /**
     * 原子释放：key 存在且值等于持有者才删除。
     * 返回值 1=释放成功，0=锁已不属于自己（过期被别人抢走），不删。
     */
    public static final String UNLOCK_LUA =
            "if redis.call('GET', KEYS[1]) == ARGV[1] then " +
            "    return redis.call('DEL', KEYS[1]) " +
            "else " +
            "    return 0 " +
            "end";

    private final StringRedisTemplate redisTemplate;

    public RedisDistributedLock(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryLock(String key, String value, long waitMs, long leaseMs) {
        long deadline = System.currentTimeMillis() + waitMs;
        while (true) {
            // SET key value NX EX lease：原子完成「不存在才设置 + 租约」
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(key, value, leaseMs, TimeUnit.MILLISECONDS);
            if (Boolean.TRUE.equals(acquired)) {
                return true;
            }
            if (System.currentTimeMillis() >= deadline) {
                return false; // 等待超时（waitMs=0 时即抢不到立即返回）
            }
            sleep(50);
        }
    }

    @Override
    public void unlock(String key, String value) {
        try {
            DefaultRedisScript<Long> script = new DefaultRedisScript<>(UNLOCK_LUA, Long.class);
            Long result = redisTemplate.execute(script, Collections.singletonList(key), value);
            if (result == null || result == 0) {
                log.warn("释放锁 [{}] 被跳过：锁已不属于本持有者（可能已过期转移）", key);
            }
        } catch (Exception e) {
            // 释放失败不阻断业务：租约到期自然兜底
            log.error("释放锁 [{}] 异常（租约到期可兜底）", key, e);
        }
    }

    private void sleep(long ms) {
        try {
            TimeUnit.MILLISECONDS.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

package com.example.dst.lock;

/**
 * 分布式锁接口。
 *
 * <p>抽象成接口的两个理由：① 实现可替换（Redis / Redisson / DB 锁）；
 * ② 静态 Redis 操作难以单测，接口可直接 mock——与 41 章
 * TokenValidator 同一套路。</p>
 */
public interface DistributedLock {

    /**
     * 尝试加锁。
     *
     * @param key     锁标识
     * @param value   持有者标识（建议 UUID），释放时校验防误删
     * @param waitMs  最大等待时间；0 = 抢不到立即返回
     * @param leaseMs 租约（自动过期时间）——防持锁实例崩溃后死锁，
     *                也是故障转移的机制基础
     * @return 是否抢到
     */
    boolean tryLock(String key, String value, long waitMs, long leaseMs);

    /**
     * 释放锁：只有 value 匹配（还是自己的锁）才删除。
     * 实现内部必须原子完成「校验 value + 删除」（Lua）。
     */
    void unlock(String key, String value);
}

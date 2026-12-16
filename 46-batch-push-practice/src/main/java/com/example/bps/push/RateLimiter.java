package com.example.bps.push;

import java.util.concurrent.TimeUnit;

/**
 * 简单限速器（sleep 控速）：推送场景保护下游网关的最低成本方案。
 *
 * <p>原理：每次 take() 保证与上次间隔不小于 intervalNanos——
 * 单线程下精确；多线程下每台工作线程各持一个实例即可。
 * 对比令牌桶/漏桶：sleep 控速零依赖、行为直白，缺点是阻塞线程
 * （线程池够用时反而是优点：天然背压）；需要突发吞吐时换
 * Guava RateLimiter（令牌桶）。</p>
 */
public class RateLimiter {

    private final long intervalNanos;
    private long nextNanos;

    /**
     * @param permitsPerSecond 每秒允许的推送条数（0 表示不限速）
     */
    public RateLimiter(int permitsPerSecond) {
        this.intervalNanos = permitsPerSecond <= 0 ? 0 : 1_000_000_000L / permitsPerSecond;
        this.nextNanos = System.nanoTime();
    }

    /** 获取一个放行名额；需要时 sleep 到下一个可用时刻 */
    public void take() {
        if (intervalNanos <= 0) {
            return;
        }
        synchronized (this) {
            long now = System.nanoTime();
            if (now < nextNanos) {
                long sleepNanos = nextNanos - now;
                try {
                    TimeUnit.NANOSECONDS.sleep(sleepNanos);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                now = nextNanos;
            }
            nextNanos = now + intervalNanos;
        }
    }
}

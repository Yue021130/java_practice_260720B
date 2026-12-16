package com.example.bps.push;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 限速器单测：间隔语义与不限速直通。
 */
class RateLimiterTest {

    @Test
    @DisplayName("100/s：两次 take 间隔不小于 10ms")
    void enforcesInterval() {
        RateLimiter limiter = new RateLimiter(100);
        limiter.take(); // 第一次立即放行
        long start = System.nanoTime();
        limiter.take();
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs >= 8, "间隔应约 10ms，实际 " + elapsedMs + "ms（含调度误差）");
    }

    @Test
    @DisplayName("rate<=0：不限速直通，零延迟")
    void unlimited() {
        RateLimiter limiter = new RateLimiter(0);
        long start = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            limiter.take();
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs < 100, "不限速时 1000 次 take 应接近零耗时");
    }

    @Test
    @DisplayName("超速消费被压平：10 次连续 take 总时长 ≈ 10 个间隔")
    void smoothsBurst() {
        RateLimiter limiter = new RateLimiter(1000); // 间隔 1ms
        limiter.take();
        long start = System.nanoTime();
        for (int i = 0; i < 10; i++) {
            limiter.take();
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs >= 8, "突发 10 次应被压平到 ~10ms，实际 " + elapsedMs + "ms");
    }
}

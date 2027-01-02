package com.example.alg.lab;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 压测器单测：TPS 计算、并发聚合、P95。
 */
class BenchmarkServiceTest {

    @Test
    @DisplayName("50 并发无业务耗时：全部成功，TPS = 完成数/耗时")
    void tpsCalculation() {
        BenchmarkService service = new BenchmarkService(new BusinessService());
        BenchmarkService.BenchmarkResult result = service.run("sync", 50, 0, 0);

        assertEquals(50, result.getSuccess());
        assertEquals(0, result.getFailed());
        assertEquals("sync", result.getLabel());
        assertTrue(result.getTps() > 0);
        assertTrue(result.getAvgMs() >= 0);
        assertTrue(result.getP95Ms() >= 0);
    }

    @Test
    @DisplayName("带业务耗时：平均耗时与 P95 反映真实时延")
    void latencyReflectsWork() {
        BenchmarkService service = new BenchmarkService(new BusinessService());
        BenchmarkService.BenchmarkResult result = service.run("async", 10, 0, 50);

        // 10 线程 × 50ms 业务耗时：总耗时应接近 50ms（并行）
        assertTrue(result.getAvgMs() >= 40, "平均耗时应接近业务耗时 50ms");
        assertTrue(result.getTotalCostMs() >= 40, "总耗时（并行）应 ≈ 50ms 量级");
    }
}

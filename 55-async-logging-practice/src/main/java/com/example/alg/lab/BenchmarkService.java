package com.example.alg.lab;

import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 压测器：线程池并发调业务方法，统计 TPS / 平均耗时 / P95。
 *
 * <p>压测口径说明（如实）：应用内线程池直接调 BusinessService，
 * 不经 Tomcat/HTTP——结论只反映<strong>日志路径开销的差异</strong>
 * （同步写文件 vs 入队），不含网络层。生产级压测应打真实 HTTP
 * 接口（JMeter/wrk），本工具用于演示日志路径本身的差异。</p>
 */
@Slf4j
@Service
public class BenchmarkService {

    private final BusinessService businessService;

    public BenchmarkService(BusinessService businessService) {
        this.businessService = businessService;
    }

    /**
     * 压测：threads 个线程并发各调 businessService.process 一次。
     *
     * @param threads       并发数
     * @param logLines      每请求日志行数
     * @param workMs        模拟业务耗时
     * @param label         场景标签（sync/async）
     */
    public BenchmarkResult run(String label, int threads, int logLines, long workMs) {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch fire = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        AtomicLong totalNanos = new AtomicLong();
        List<Long> latencies = new ArrayList<>(threads);
        Object latencyLock = new Object();

        List<Callable<Void>> jobs = new ArrayList<>(threads);
        for (int i = 0; i < threads; i++) {
            jobs.add(() -> {
                ready.countDown();
                fire.await();
                long start = System.nanoTime();
                try {
                    businessService.process(logLines, workMs);
                    success.incrementAndGet();
                } catch (Exception e) {
                    failed.incrementAndGet();
                } finally {
                    long elapsed = System.nanoTime() - start;
                    totalNanos.addAndGet(elapsed);
                    synchronized (latencyLock) {
                        latencies.add(elapsed);
                    }
                }
                return null;
            });
        }

        long start = System.currentTimeMillis();
        try {
            List<Future<Void>> futures = new ArrayList<>();
            for (Callable<Void> job : jobs) {
                futures.add(pool.submit(job));
            }
            ready.await(10, TimeUnit.SECONDS);
            fire.countDown();
            pool.shutdown();
            pool.awaitTermination(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        long costMs = System.currentTimeMillis() - start;

        List<Long> sorted = new ArrayList<>(latencies);
        sorted.sort(Long::compareTo);
        long p95 = sorted.isEmpty() ? 0 : sorted.get((int) (sorted.size() * 0.95));
        long avg = sorted.isEmpty() ? 0 : totalNanos.get() / sorted.size();

        return new BenchmarkResult(label, threads, logLines,
                success.get(), failed.get(), costMs,
                costMs == 0 ? success.get() * 1000 : success.get() * 1000 / costMs,
                avg / 1_000_000, p95 / 1_000_000);
    }

    @Value
    public static class BenchmarkResult {
        String label;
        int threads;
        int logLinesPerRequest;
        int success;
        int failed;
        long totalCostMs;
        /** 每秒请求数（完成数/总耗时） */
        long tps;
        long avgMs;
        long p95Ms;
    }
}

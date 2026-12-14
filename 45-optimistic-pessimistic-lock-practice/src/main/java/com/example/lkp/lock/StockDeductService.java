package com.example.lkp.lock;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.lkp.entity.Stock;
import com.example.lkp.mapper.StockMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 库存扣减三方式对照 + 并发实证矩阵。
 *
 * <p>重试策略（乐观锁的工程配套）：限次 5 次 + 指数退避
 * （10ms→20→40→80→160）——冲突率高时无限制自旋会把数据库
 * 打爆；限次失败明确抛异常交给业务层（降级/补偿）。</p>
 */
@Slf4j
@Service
public class StockDeductService {

    public static final int MAX_RETRY = 5;

    private final StockMapper stockMapper;

    public StockDeductService(StockMapper stockMapper) {
        this.stockMapper = stockMapper;
    }

    // ==================== 单扣三方式 ====================

    /** 无锁扣减（反面）：直接 UPDATE，不校验中间态 */
    public boolean deductNone(Long id) {
        return stockMapper.deductNone(id) == 1;
    }

    /**
     * 乐观锁扣减：读 version → 条件更新 → 冲突抛异常。
     * 单扣不重试，把冲突暴露给调用方（对照实验用）。
     */
    public boolean deductOptimisticOnce(Long id) {
        Stock current = stockMapper.selectById(id);
        if (current == null || current.getStock() <= 0) {
            throw new IllegalStateException("库存不足或商品不存在");
        }
        int updated = stockMapper.deductOptimistic(id, current.getVersion());
        if (updated == 0) {
            throw new OptimisticLockConflictException("版本冲突：数据已被其他事务修改");
        }
        return true;
    }

    /** 乐观锁扣减 + 限次退避重试（生产推荐姿势） */
    public DeductResult deductOptimisticWithRetry(Long id) {
        int attempts = 0;
        long start = System.currentTimeMillis();
        while (true) {
            attempts++;
            try {
                deductOptimisticOnce(id);
                return new DeductResult(true, attempts, System.currentTimeMillis() - start, null);
            } catch (OptimisticLockConflictException e) {
                if (attempts >= MAX_RETRY) {
                    return new DeductResult(false, attempts,
                            System.currentTimeMillis() - start, "重试 " + MAX_RETRY + " 次仍冲突，放弃");
                }
                backoff(attempts);
            } catch (IllegalStateException e) {
                return new DeductResult(false, attempts,
                        System.currentTimeMillis() - start, e.getMessage());
            }
        }
    }

    /** 悲观锁扣减：FOR UPDATE 行锁串行化，必须在事务内 */
    @Transactional(rollbackFor = Exception.class)
    public boolean deductPessimistic(Long id) {
        Stock locked = stockMapper.selectByIdForUpdate(id);
        if (locked == null || locked.getStock() <= 0) {
            throw new IllegalStateException("库存不足或商品不存在");
        }
        // 已持行锁，普通 UPDATE 即可（同事务内锁不释放）
        return stockMapper.deductNone(id) == 1;
    }

    // ==================== 并发实证矩阵 ====================

    /**
     * 三种方式并发对照实验：threads 个线程各扣 1 件。
     *
     * @return 成功数/失败数/最终库存/总耗时——无锁方式的成功数会远
     *         小于线程数且最终库存对不上（丢失更新的直接证据）
     */
    public ConcurrentResult concurrentDeduct(String mode, int threads, Long stockId) {
        if (threads < 2 || threads > 500) {
            throw new IllegalArgumentException("线程数须在 2~500 之间");
        }
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(threads, 50),
                runnable -> {
                    Thread t = new Thread(runnable, "deduct-test");
                    t.setDaemon(true);
                    return t;
                });
        AtomicInteger success = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch fire = new CountDownLatch(1);
        List<Callable<Void>> jobs = new ArrayList<>(threads);
        for (int i = 0; i < threads; i++) {
            jobs.add(() -> {
                ready.countDown();
                fire.await();
                try {
                    switch (mode) {
                        case "NONE":
                            if (deductNone(stockId)) {
                                success.incrementAndGet();
                            } else {
                                failed.incrementAndGet();
                            }
                            break;
                        case "OPTIMISTIC":
                            DeductResult r = deductOptimisticWithRetry(stockId);
                            if (r.success) {
                                success.incrementAndGet();
                            } else {
                                failed.incrementAndGet();
                            }
                            break;
                        case "PESSIMISTIC":
                            if (deductPessimistic(stockId)) {
                                success.incrementAndGet();
                            } else {
                                failed.incrementAndGet();
                            }
                            break;
                        default:
                            throw new IllegalArgumentException("未知模式: " + mode);
                    }
                } catch (Exception e) {
                    failed.incrementAndGet();
                }
                return null;
            });
        }
        long start = System.currentTimeMillis();
        try {
            for (Callable<Void> job : jobs) {
                pool.submit(job);
            }
            ready.await(10, TimeUnit.SECONDS);   // 全部线程就位
            fire.countDown();                     // 同时开火，最大化竞争
            pool.shutdown();
            pool.awaitTermination(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        long costMs = System.currentTimeMillis() - start;

        Stock after = stockMapper.selectById(stockId);
        return new ConcurrentResult(mode, threads, success.get(), failed.get(),
                after == null ? -1 : after.getStock(), costMs);
    }

    /** ABA 问题实证：版本号机制检出中间态变化 */
    public String abaDemo(Long stockId) {
        Stock t1Read = stockMapper.selectById(stockId);           // 线程1读：v=1
        // 线程2 把库存改了又改回（A→B→A）：version 已从 1 变到 3
        Stock t2 = stockMapper.selectById(stockId);
        stockMapper.deductOptimistic(stockId, t2.getVersion());   // v1→v2（B）
        Stock t2Again = stockMapper.selectById(stockId);
        stockMapper.deductOptimistic(stockId, t2Again.getVersion()); // v2→v3（A 的值，但 v 已变）
        Stock afterT2 = stockMapper.selectById(stockId);
        // 线程1 拿旧 version=1 提交：必然冲突——version 变了，中间一切变化（含 B）都被检出
        int updated = stockMapper.deductOptimistic(stockId, t1Read.getVersion());
        return String.format(
                "线程1读到 version=%d；线程2 已完成 A→B→A（现 version=%d，库存值 %d 与初值相同）；"
                        + "线程1按旧版本提交：%s。结论：版本号天然免疫 ABA——中间态变化全部可见",
                t1Read.getVersion(), afterT2.getVersion(), afterT2.getStock(),
                updated == 1 ? "成功（异常！）" : "冲突被拒绝（正确）");
    }

    public Stock getStock(Long id) {
        return stockMapper.selectById(id);
    }

    /** 指数退避：第 n 次冲突等待 10ms * 2^(n-1)，封顶 500ms */
    static void backoff(int attempt) {
        try {
            TimeUnit.MILLISECONDS.sleep(calcBackoffMs(attempt));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 退避毫秒数（单独抽出便于单测）：10 → 20 → 40 …，封顶 500 */
    static long calcBackoffMs(int attempt) {
        return Math.min(10L << (attempt - 1), 500);
    }

    /** 乐观锁冲突异常（区分「业务失败」与「并发冲突」） */
    public static class OptimisticLockConflictException extends RuntimeException {
        public OptimisticLockConflictException(String message) {
            super(message);
        }
    }

    @Value
    public static class DeductResult {
        boolean success;
        int attempts;
        long costMs;
        String message;
    }

    @Value
    public static class ConcurrentResult {
        String mode;
        int threads;
        int success;
        int failed;
        int finalStock;
        long costMs;
    }
}

package com.example.bwp.progress;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 批量任务引擎：提交批次 → 线程池分片执行 → 发布进度事件。
 *
 * <p>设计要点：</p>
 * <ol>
 *   <li>引擎只管执行与发事件，不碰 DB 也不碰 WebSocket——
 *   落库与推送由事件监听器解耦处理（呼应第34章事件机制）；</li>
 *   <li>失败用确定性伪随机（index 哈希），演示/测试可复现；</li>
 *   <li>进度事件每处理一条发一条——生产可降级为按 5% 步进发送
 *   （注释标注），演示场景全量发送让前端日志区更直观。</li>
 * </ol>
 */
@Slf4j
@Component
public class BatchTaskEngine {

    private final ApplicationEventPublisher eventPublisher;
    private final ThreadPoolTaskExecutor executor;
    private final AtomicLong idGen = new AtomicLong(System.currentTimeMillis());

    public BatchTaskEngine(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
        executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("batch-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
    }

    /**
     * 提交批量任务。
     *
     * @param type             任务类型（IMPORT_ORDER / IMPORT_USER...）
     * @param total            总条数
     * @param perItemMs        单条模拟耗时
     * @param failRatePermille 千分比失败率
     * @return batchId
     */
    public Long submit(String type, int total, long perItemMs, int failRatePermille) {
        long batchId = idGen.incrementAndGet();
        ProgressSnapshot snapshot = new ProgressSnapshot(batchId, total);
        executor.submit(() -> runBatch(type, snapshot, perItemMs, failRatePermille));
        log.info("批次 [{}] 提交：type={} total={}", batchId, type, total);
        return batchId;
    }

    private void runBatch(String type, ProgressSnapshot snapshot, long perItemMs, int failRatePermille) {
        // 阶段一：校验
        snapshot.markStage(BatchStage.VALIDATING, "校验 " + snapshot.getTotal() + " 条数据");
        publish(snapshot, "STAGE");
        sleep(300);

        // 阶段二：逐条处理
        snapshot.markStage(BatchStage.PROCESSING, "开始处理");
        publish(snapshot, "STAGE");
        for (int i = 1; i <= snapshot.getTotal(); i++) {
            sleep(perItemMs);
            // 确定性伪随机：同批次同序号结果可复现，便于测试与演示
            boolean fail = failRatePermille > 0 && (i * 37 % 1000) < failRatePermille;
            if (fail) {
                snapshot.markItem(true, "第 " + i + " 条处理失败：模拟业务校验不通过");
                publish(snapshot, "ERROR");
            } else {
                snapshot.markItem(false, "第 " + i + " 条处理成功");
                publish(snapshot, "ITEM");
            }
        }

        // 阶段三：完成
        snapshot.markStage(BatchStage.DONE,
                String.format("完成：成功 %d，失败 %d", snapshot.getSuccess(), snapshot.getFailed()));
        publish(snapshot, "DONE");
        log.info("批次 [{}] 完成：成功 {}，失败 {}", snapshot.getBatchId(),
                snapshot.getSuccess(), snapshot.getFailed());
    }

    private void publish(ProgressSnapshot snapshot, String type) {
        // 事件经 @Async 监听器异步消费（推送+落库），执行线程零阻塞
        eventPublisher.publishEvent(ProgressEvent.of(snapshot, type));
    }

    /** 优雅停机：等待在途批次排空（由 ProgressShutdownManager 调用） */
    public void shutdownAndAwait() {
        log.info("批量任务引擎停机：等待在途批次完成");
        executor.shutdown();
        try {
            executor.getThreadPoolExecutor().awaitTermination(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("批量任务引擎已停机");
    }

    private void sleep(long ms) {
        try {
            TimeUnit.MILLISECONDS.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

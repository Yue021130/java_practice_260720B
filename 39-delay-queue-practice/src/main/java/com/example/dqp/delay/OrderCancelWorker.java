package com.example.dqp.delay;

import com.example.dqp.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 订单取消执行器：@Scheduled 抢到的取消任务在这里异步执行。
 *
 * <p>拆成独立线程池的原因：@Scheduled 默认调度线程只有一个，
 * tick 里不能做耗时操作（否则扫描周期被拖垮）——tick 只负责
 * 「抢单 + 提交」，真正取消订单的 DB 操作在本线程池执行。</p>
 *
 * <p>优雅停机：waitForTasksToCompleteOnShutdown + awaitTermination
 * 保证停机时已提交的取消任务全部跑完；shutdownAndAwait() 供
 * GracefulShutdownManager 在 @PreDestroy 中显式调用（双保险）。</p>
 */
@Slf4j
@Component
public class OrderCancelWorker {

    private final OrderService orderService;
    private final ThreadPoolTaskExecutor executor;
    private final AtomicLong submitted = new AtomicLong();
    private final AtomicLong completed = new AtomicLong();

    public OrderCancelWorker(OrderService orderService) {
        this.orderService = orderService;
        executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("cancel-");
        executor.setTaskDecorator(new MdcTaskDecorator());
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
    }

    /** 提交一个取消任务（由 DelayQueueConsumer 调用） */
    public void submit(Long orderId) {
        submitted.incrementAndGet();
        executor.submit(() -> {
            try {
                doCancel(orderId);
            } finally {
                completed.incrementAndGet();
            }
        });
    }

    /** 实际取消：状态机条件 update，幂等（重复投递/并发消费安全） */
    private void doCancel(Long orderId) {
        boolean cancelled = orderService.cancelIfPending(orderId);
        log.info("延迟取消订单 [{}]：{}", orderId,
                cancelled ? "已取消" : "无需处理（已支付或已取消，幂等跳过）");
    }

    public long getSubmitted() {
        return submitted.get();
    }

    public long getCompleted() {
        return completed.get();
    }

    /** 优雅停机：等待在途任务排空（@PreDestroy 中调用） */
    public void shutdownAndAwait() {
        log.info("取消执行器停机：等待在途任务完成（已提交 {}，已完成 {}）",
                submitted.get(), completed.get());
        executor.shutdown();
        try {
            executor.getThreadPoolExecutor().awaitTermination(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        log.info("取消执行器已停机，未完成任务数 {}", submitted.get() - completed.get());
    }
}

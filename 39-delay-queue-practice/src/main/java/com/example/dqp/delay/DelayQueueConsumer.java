package com.example.dqp.delay;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 延迟队列消费者：**@Scheduled 定时任务**是本章优雅停机设计的核心。
 *
 * <p>为什么用 @Scheduled 而不是裸线程循环：</p>
 * <ol>
 *   <li>任务受 Spring 生命周期管理——graceful 停机时容器自动停止
 *   触发新 tick，不需要自己处理线程中断；</li>
 *   <li>调度线程池由容器托管，不会出现「自己的线程没停干净、
 *   进程挂住退不出」的坑；</li>
 *   <li>pause/resume 一个 volatile 标志位即可演练「停止消费」。</li>
 * </ol>
 *
 * <p>tick 只做轻量的「Lua 抢单 + 提交线程池」，保证 1 秒扫描周期
 * 不被 DB 操作拖垮；超时订单的实际取消在 OrderCancelWorker 执行。</p>
 */
@Slf4j
@Component
public class DelayQueueConsumer {

    private static final int BATCH_SIZE = 50;

    private final RedisDelayQueue delayQueue;
    private final OrderCancelWorker worker;
    /** 运行标志：pause/resume 与优雅停机的双保险（@Scheduled 触发检查） */
    private final AtomicBoolean running = new AtomicBoolean(true);

    public DelayQueueConsumer(RedisDelayQueue delayQueue, OrderCancelWorker worker) {
        this.delayQueue = delayQueue;
        this.worker = worker;
    }

    @Scheduled(fixedDelay = 1000)
    public void consumerTick() {
        if (!running.get()) {
            return;
        }
        List<Long> grabbed = delayQueue.grabExpired(BATCH_SIZE);
        for (Long orderId : grabbed) {
            worker.submit(orderId);
        }
        if (!grabbed.isEmpty()) {
            log.info("本轮抢到 {} 条到期消息，已提交取消", grabbed.size());
        }
    }

    /** 暂停消费（演练/运维开关）——注意：暂停期间到期消息留在 ZSET，恢复后补消费 */
    public void pause() {
        running.set(false);
        log.warn("延迟队列消费已暂停（到期消息将堆积在 ZSET，恢复后补消费）");
    }

    public void resume() {
        running.set(true);
        log.info("延迟队列消费已恢复");
    }

    public boolean isRunning() {
        return running.get();
    }
}

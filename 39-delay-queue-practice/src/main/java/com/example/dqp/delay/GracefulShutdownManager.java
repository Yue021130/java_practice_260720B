package com.example.dqp.delay;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;

/**
 * 优雅停机管理器：把停机过程显式化、可观测。
 *
 * <p>配合 application.yml 的 server.shutdown=graceful，完整停机链：</p>
 * <ol>
 *   <li>SIGTERM → Boot 关闭 Web 容器，停止接收新 HTTP 请求
 *   （新请求由负载均衡/K8s Service 转走）；</li>
 *   <li>Spring 生命周期停止 @Scheduled 调度——不再触发新的
 *   consumerTick / 补偿扫描；</li>
 *   <li>本类的 @PreDestroy：running=false 双保险 + 取消执行器
 *   shutdownAndAwait() 排活在途任务（超时 30s）；</li>
 *   <li>容器关闭 Redis/MySQL 连接，进程退出。</li>
 * </ol>
 *
 * <p>K8s 部署建议：preStop hook `sleep 5`（等 Endpoint 摘除传播）
 * + terminationGracePeriodSeconds ≥ 35（= 停机预算 20s + 余量）。</p>
 */
@Slf4j
@Component
public class GracefulShutdownManager {

    private final DelayQueueConsumer consumer;
    private final OrderCancelWorker worker;

    public GracefulShutdownManager(DelayQueueConsumer consumer, OrderCancelWorker worker) {
        this.consumer = consumer;
        this.worker = worker;
    }

    @PreDestroy
    public void onShutdown() {
        log.info("===== 优雅停机开始 =====");
        // ① 双保险：即使 @Scheduled 已停触发，也阻断任何在途 tick 的抢单
        consumer.pause();
        // ② 等已抢到的取消任务全部执行完
        worker.shutdownAndAwait();
        // ③ Redis/MySQL 连接由容器后续统一关闭；
        //    ZSET 中的未消费消息持久化在 Redis，重启后继续消费
        log.info("===== 优雅停机完成：未消费消息保留在 Redis，重启后自动续消费 =====");
    }
}

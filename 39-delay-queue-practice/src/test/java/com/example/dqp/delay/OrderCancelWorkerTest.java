package com.example.dqp.delay;

import com.example.dqp.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * 取消执行器单测：提交-完成计数与优雅停机排空语义。
 * OrderService 用 Mockito mock（不关心其构造），不依赖 Redis/MySQL。
 */
class OrderCancelWorkerTest {

    private OrderService orderService;
    private OrderCancelWorker worker;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        worker = new OrderCancelWorker(orderService);
    }

    @Test
    @DisplayName("提交任务后 cancelIfPending 被调用，提交/完成计数一致")
    void submitAndComplete() throws Exception {
        CountDownLatch latch = new CountDownLatch(3);
        doAnswer(inv -> {
            latch.countDown();
            return true;
        }).when(orderService).cancelIfPending(anyLong());

        worker.submit(101L);
        worker.submit(102L);
        worker.submit(103L);

        assertTrue(latch.await(5, TimeUnit.SECONDS), "3 个任务应全部执行");
        assertEquals(3, worker.getSubmitted());
        // 完成计数最终也会到 3（稍作等待，finally 块递增）
        long deadline = System.currentTimeMillis() + 5000;
        while (worker.getCompleted() < 3 && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        assertEquals(3, worker.getCompleted());
        verify(orderService, times(3)).cancelIfPending(anyLong());
        worker.shutdownAndAwait();
    }

    @Test
    @DisplayName("优雅停机：shutdownAndAwait 等待在途任务排空后才返回")
    void shutdownDrainsInFlight() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(inv -> {
            started.countDown();
            release.await(5, TimeUnit.SECONDS);
            return true;
        }).when(orderService).cancelIfPending(anyLong());

        worker.submit(201L);
        assertTrue(started.await(5, TimeUnit.SECONDS));

        // 任务还在跑（release 未放行）时调用停机，应阻塞等待
        Thread shutdownThread = new Thread(worker::shutdownAndAwait);
        shutdownThread.start();
        Thread.sleep(200);
        assertTrue(shutdownThread.isAlive(), "在途任务未完成，停机线程应等待");

        release.countDown();
        shutdownThread.join(5000);
        assertFalse(shutdownThread.isAlive(), "任务排完后停机线程应退出");
        assertEquals(1, worker.getCompleted());
    }
}

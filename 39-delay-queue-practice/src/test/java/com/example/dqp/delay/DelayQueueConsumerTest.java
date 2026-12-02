package com.example.dqp.delay;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * 消费者单测：pause 后 tick 不再抢单（优雅停机第一道闸），resume 恢复。
 */
class DelayQueueConsumerTest {

    private RedisDelayQueue delayQueue;
    private OrderCancelWorker worker;
    private DelayQueueConsumer consumer;

    @BeforeEach
    void setUp() {
        delayQueue = mock(RedisDelayQueue.class);
        worker = mock(OrderCancelWorker.class);
        consumer = new DelayQueueConsumer(delayQueue, worker);
    }

    @Test
    @DisplayName("正常运行：tick 抢到消息并提交 worker")
    void normalTick() {
        when(delayQueue.grabExpired(anyInt())).thenReturn(Arrays.asList(1L, 2L));
        consumer.consumerTick();
        verify(worker, times(2)).submit(anyLong());
    }

    @Test
    @DisplayName("pause 后 tick 空转：不查 Redis 不提交（停机/演练双保险）")
    void pauseStopsTick() {
        consumer.pause();
        consumer.consumerTick();
        verifyNoInteractions(delayQueue);
        verifyNoInteractions(worker);
        assertFalse(consumer.isRunning());
    }

    @Test
    @DisplayName("resume 后恢复正常消费")
    void resumeRestores() {
        consumer.pause();
        consumer.resume();
        when(delayQueue.grabExpired(anyInt())).thenReturn(Collections.singletonList(9L));
        consumer.consumerTick();
        verify(worker).submit(9L);
        assertTrue(consumer.isRunning());
    }

    @Test
    @DisplayName("无到期消息时不提交任何任务")
    void emptyGrab() {
        when(delayQueue.grabExpired(anyInt())).thenReturn(Collections.emptyList());
        consumer.consumerTick();
        verify(worker, never()).submit(anyLong());
    }
}

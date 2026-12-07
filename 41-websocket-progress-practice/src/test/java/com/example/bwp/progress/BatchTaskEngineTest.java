package com.example.bwp.progress;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 批量任务引擎单测：阶段顺序、事件序列、失败计数、确定性失败。
 * 用真实线程池跑小批次（total=5, perItemMs=5），事件发布器捕获事件。
 */
class BatchTaskEngineTest {

    /** 捕获事件的发布器 */
    static class CapturingPublisher implements ApplicationEventPublisher {
        final List<ProgressEvent> events = new CopyOnWriteArrayList<>();
        final CountDownLatch doneLatch;

        CapturingPublisher(CountDownLatch doneLatch) {
            this.doneLatch = doneLatch;
        }

        @Override
        public void publishEvent(Object event) {
            events.add((ProgressEvent) event);
            if (((ProgressEvent) event).getType().equals("DONE")) {
                doneLatch.countDown();
            }
        }
    }

    @Test
    @DisplayName("事件序列：STAGE(VALIDATING) → STAGE(PROCESSING) → N 条 ITEM/ERROR → DONE")
    void eventSequence() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        CapturingPublisher publisher = new CapturingPublisher(latch);
        BatchTaskEngine engine = new BatchTaskEngine(publisher);

        Long batchId = engine.submit("IMPORT_ORDER", 5, 5, 0);
        assertTrue(latch.await(10, TimeUnit.SECONDS), "批次应执行完成");

        List<ProgressEvent> events = publisher.events;
        assertEquals("STAGE", events.get(0).getType());
        assertEquals(BatchStage.VALIDATING, events.get(0).getStage());
        assertEquals("STAGE", events.get(1).getType());
        assertEquals(BatchStage.PROCESSING, events.get(1).getStage());

        long itemEvents = events.stream().filter(e -> e.getType().equals("ITEM")).count();
        assertEquals(5, itemEvents, "5 条全部成功（failRate=0）");

        ProgressEvent done = events.get(events.size() - 1);
        assertEquals("DONE", done.getType());
        assertEquals(100, done.getPercent());
        assertEquals(5, done.getSuccess());
        assertEquals(0, done.getFailed());
        assertEquals(batchId, done.getBatchId());
        engine.shutdownAndAwait();
    }

    @Test
    @DisplayName("确定性失败：failRatePermille=1000 时全部 ERROR，计数正确")
    void deterministicFailure() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        CapturingPublisher publisher = new CapturingPublisher(latch);
        BatchTaskEngine engine = new BatchTaskEngine(publisher);

        engine.submit("IMPORT_USER", 3, 5, 1000);
        assertTrue(latch.await(10, TimeUnit.SECONDS));

        ProgressEvent done = publisher.events.get(publisher.events.size() - 1);
        assertEquals(0, done.getSuccess());
        assertEquals(3, done.getFailed());
        assertEquals(100, done.getPercent(), "失败的也计入进度");
        engine.shutdownAndAwait();
    }
}

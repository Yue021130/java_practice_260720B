package com.example.evt.listener;

import com.example.evt.entity.EventRecord;
import com.example.evt.event.MatrixModes;
import com.example.evt.event.OrderCreatedEvent;
import com.example.evt.mapper.EventRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 监听器矩阵单测：先落记录再抛异常的行为（记录就是「执行过」的凭证），
 * 以及各组合是否按剧本抛异常。
 */
class MatrixListenersTest {

    private EventRecordMapper recordMapper;
    private MatrixListeners listeners;

    @BeforeEach
    void setUp() {
        recordMapper = mock(EventRecordMapper.class);
        listeners = new MatrixListeners(recordMapper);
    }

    private OrderCreatedEvent event(String mode) {
        return new OrderCreatedEvent(mode, 1L, "NO-1");
    }

    @Test
    @DisplayName("TX_SYNC_THROW【主角坑】：先插入消费记录，再抛异常")
    void txSyncThrowRecordsThenThrows() {
        assertThrows(IllegalStateException.class,
                () -> listeners.onTxSyncThrow(event(MatrixModes.TX_SYNC_THROW)));

        ArgumentCaptor<EventRecord> captor = ArgumentCaptor.forClass(EventRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(MatrixModes.TX_SYNC_THROW, captor.getValue().getMode());
        assertEquals("NO-1", captor.getValue().getOrderNo());
    }

    @Test
    @DisplayName("BEFORE_COMMIT_THROW【第二坑】：同样先记录再抛异常")
    void beforeCommitThrows() {
        assertThrows(IllegalStateException.class,
                () -> listeners.onBeforeCommitThrow(event(MatrixModes.BEFORE_COMMIT_THROW)));
        verify(recordMapper).insert(any(EventRecord.class));
    }

    @Test
    @DisplayName("AFTER_COMMIT：只记录不抛异常（提交后场景不该再炸主流程）")
    void afterCommitSafe() {
        listeners.onAfterCommit(event(MatrixModes.AFTER_COMMIT));
        verify(recordMapper).insert(any(EventRecord.class));
        // 无异常即通过
    }

    @Test
    @DisplayName("ASYNC：记录后抛异常——异步场景异常由 Handler 兜底，不在此处处理")
    void asyncThrows() {
        assertThrows(IllegalStateException.class,
                () -> listeners.onAsync(event(MatrixModes.ASYNC)));
        verify(recordMapper).insert(any(EventRecord.class));
    }
}

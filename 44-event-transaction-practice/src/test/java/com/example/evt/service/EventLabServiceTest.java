package com.example.evt.service;

import com.example.evt.entity.EventRecord;
import com.example.evt.entity.Order;
import com.example.evt.event.OrderCreatedEvent;
import com.example.evt.mapper.EventRecordMapper;
import com.example.evt.mapper.OrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 实验服务单测：两条发布路径都发布事件（订单先插入），
 * 结果判定正确读取订单与记录计数。
 */
class EventLabServiceTest {

    private OrderMapper orderMapper;
    private EventRecordMapper recordMapper;
    private ApplicationEventPublisher publisher;
    private EventLabService labService;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        recordMapper = mock(EventRecordMapper.class);
        publisher = mock(ApplicationEventPublisher.class);
        labService = new EventLabService(orderMapper, recordMapper, publisher);
    }

    @Test
    @DisplayName("createWithTx：先插订单再发布事件（事件携带 orderNo 供记录回查）")
    void createPublishesEvent() {
        when(orderMapper.insert(any(Order.class))).thenAnswer(inv -> {
            ((Order) inv.getArgument(0)).setId(99L);
            return 1;
        });

        labService.createWithTx("AFTER_COMMIT");

        ArgumentCaptor<Order> orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orderMapper).insert(orderCaptor.capture());
        assertTrue(orderCaptor.getValue().getOrderNo().startsWith("AFTER_COMMIT-"));

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(publisher).publishEvent(eventCaptor.capture());
        OrderCreatedEvent event = (OrderCreatedEvent) eventCaptor.getValue();
        assertEquals(99L, event.getOrderId());
        assertEquals(orderCaptor.getValue().getOrderNo(), event.getOrderNo());
    }

    @Test
    @DisplayName("checkOutcome：订单与记录计数分别查询，异步标记透传")
    void checkOutcome() {
        when(orderMapper.selectCount(any())).thenReturn(1L);
        when(recordMapper.selectCount(any())).thenReturn(0L);

        EventLabService.LabOutcome outcome = labService.checkOutcome("TX_SYNC_THROW", "NO-1", false);

        assertTrue(outcome.isOrderPersisted());
        assertEquals(0, outcome.getRecordCount());
        assertFalse(outcome.isAsyncMode());
    }
}

package com.example.sal.alert;

import com.example.sal.entity.AlertRecord;
import com.example.sal.mapper.AlertRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 告警服务单测：扇出隔离、冷却去重、落库字段、时效记录。
 */
class AlertServiceTest {

    private AlertChannel okChannel;
    private AlertChannel failChannel;
    private AlertRecordMapper recordMapper;
    private AlertService alertService;

    @BeforeEach
    void setUp() {
        okChannel = mock(AlertChannel.class);
        failChannel = mock(AlertChannel.class);
        recordMapper = mock(AlertRecordMapper.class);
        alertService = new AlertService(Arrays.asList(okChannel, failChannel), recordMapper);

        when(okChannel.channelName()).thenReturn("wecom");
        when(okChannel.isEnabled()).thenReturn(true);
        when(okChannel.send(any())).thenReturn(ChannelResult.ok("wecom"));

        when(failChannel.channelName()).thenReturn("dingtalk");
        when(failChannel.isEnabled()).thenReturn(true);
        when(failChannel.send(any())).thenReturn(ChannelResult.fail("dingtalk", "网络超时"));
    }

    @Test
    @DisplayName("扇出：双通道逐个发送并落库，单通道失败不影响另一通道")
    void fanoutAndIsolation() {
        List<ChannelResult> results = alertService.send(
                AlertMessage.logError("com.example.Test", "炸了", "stack..."));

        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess());
        assertFalse(results.get(1).isSuccess());
        verify(recordMapper, times(2)).insert(any(AlertRecord.class));
    }

    @Test
    @DisplayName("冷却：同指纹 1 分钟内只推一次（异常刷屏防轰炸）")
    void cooldownDedup() {
        AlertMessage m1 = AlertMessage.logError("com.example.A", "err1", "");
        AlertMessage m2 = AlertMessage.logError("com.example.A", "err2", "");

        alertService.send(m1); // 第 1 条：推
        alertService.send(m2); // 同 logger 冷却中：不推

        verify(okChannel, times(1)).send(any());
    }

    @Test
    @DisplayName("不同 logger 的 ERROR 不走同一个冷却键")
    void cooldownPerLogger() {
        alertService.send(AlertMessage.logError("com.example.A", "err", ""));
        alertService.send(AlertMessage.logError("com.example.B", "err", ""));
        verify(okChannel, times(2)).send(any());
    }

    @Test
    @DisplayName("落库字段完整：source/channel/title/content/success（每通道一条）")
    void recordFields() {
        alertService.send(AlertMessage.sensitiveOp("删除订单", "admin", "参数: 1"));

        ArgumentCaptor<AlertRecord> captor = ArgumentCaptor.forClass(AlertRecord.class);
        verify(recordMapper, times(2)).insert(captor.capture());
        AlertRecord saved = captor.getAllValues().stream()
                .filter(r -> "wecom".equals(r.getChannel()))
                .findFirst().orElseThrow();
        assertEquals("SENSITIVE_OP", saved.getSource());
        assertTrue(saved.getTitle().contains("删除订单"));
        assertTrue(saved.getContent().contains("admin"));
        assertEquals(1, saved.getSuccess().intValue());
    }

    @Test
    @DisplayName("时效记录：send 后 getLastLatency 可读")
    void latencyRecorded() {
        assertNull(alertService.getLastLatency());
        alertService.send(AlertMessage.logError("com.example.C", "err", ""));
        assertNotNull(alertService.getLastLatency());
        assertTrue(alertService.getLastLatency().isAnySuccess());
    }
}

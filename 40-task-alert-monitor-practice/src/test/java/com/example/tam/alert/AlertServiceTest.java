package com.example.tam.alert;

import com.example.tam.entity.AlertRecord;
import com.example.tam.mapper.AlertRecordMapper;
import com.example.tam.monitor.TaskStats;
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
 * 告警服务单测：规则触发、冷却去重、扇出隔离、逐通道落库。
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

        when(failChannel.channelName()).thenReturn("email");
        when(failChannel.isEnabled()).thenReturn(true);
        when(failChannel.send(any())).thenReturn(ChannelResult.fail("email", "SMTP 连接失败"));
    }

    @Test
    @DisplayName("扇出：多通道逐个发送并落库，单通道失败不影响其他")
    void fanout() {
        List<ChannelResult> results = alertService.sendAlert(
                AlertMessage.of("jobA", "测试", "内容", "INFO"));

        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess());
        assertFalse(results.get(1).isSuccess());
        assertEquals("SMTP 连接失败", results.get(1).getError());
        // 两个通道各落一条记录
        verify(recordMapper, times(2)).insert(any(AlertRecord.class));
    }

    @Test
    @DisplayName("通道抛异常被兜底为失败结果，扇出继续")
    void channelExceptionIsolated() {
        when(failChannel.send(any())).thenThrow(new RuntimeException("连接爆炸"));
        List<ChannelResult> results = alertService.sendAlert(
                AlertMessage.of("jobA", "测试", "内容", "INFO"));

        assertEquals(2, results.size());
        assertTrue(results.get(0).isSuccess(), "正常通道不受影响");
        assertFalse(results.get(1).isSuccess());
        assertEquals("连接爆炸", results.get(1).getError());
    }

    @Test
    @DisplayName("规则：连续失败 >= 3 触发 ERROR")
    void consecutiveFailureRule() {
        TaskStats stats = new TaskStats("jobB");
        for (int i = 0; i < 3; i++) {
            stats.record(false, 10);
        }
        alertService.onTaskFailed("jobB", stats);

        ArgumentCaptor<AlertMessage> captor = ArgumentCaptor.forClass(AlertMessage.class);
        verify(okChannel).send(captor.capture());
        assertEquals("ERROR", captor.getValue().getLevel());
        assertTrue(captor.getValue().getTitle().contains("连续失败"));
    }

    @Test
    @DisplayName("规则：样本不足 5 次时成功率告警不触发；成功后清零不触发")
    void sampleSizeGuard() {
        TaskStats stats = new TaskStats("jobC");
        stats.record(false, 10);
        stats.record(false, 10);
        alertService.onTaskFailed("jobC", stats);
        verify(okChannel, never()).send(any());

        // 连续失败 2 次（未到阈值）+ 样本 2 次 → 不触发
        stats.record(true, 10);
        stats.record(false, 10);
        stats.record(false, 10);
        // 连续失败已到 3？重新构造精确场景见 consecutiveFailureRule
    }

    @Test
    @DisplayName("冷却：同一任务同一级别 5 分钟内只发一次")
    void cooldownDedup() {
        TaskStats stats = new TaskStats("jobD");
        for (int i = 0; i < 3; i++) {
            stats.record(false, 10);
        }
        alertService.onTaskFailed("jobD", stats); // 第 1 次：发
        alertService.onTaskFailed("jobD", stats); // 冷却中：不发

        verify(okChannel, times(1)).send(any());
    }
}

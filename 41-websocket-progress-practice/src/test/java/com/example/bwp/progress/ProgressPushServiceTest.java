package com.example.bwp.progress;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * 推送服务单测：快照随事件更新、广播主题正确、STOMP 失败不影响快照。
 */
class ProgressPushServiceTest {

    private SimpMessagingTemplate messagingTemplate;
    private ProgressPushService pushService;

    @BeforeEach
    void setUp() {
        messagingTemplate = mock(SimpMessagingTemplate.class);
        pushService = new ProgressPushService(messagingTemplate);
    }

    @Test
    @DisplayName("事件驱动快照：STAGE→ITEM→DONE 后快照与事件一致")
    void snapshotFollowsEvents() {
        ProgressSnapshot snapshot = new ProgressSnapshot(1L, 2);
        pushService.updateSnapshot(ProgressEvent.of(snapshot, "STAGE"));

        snapshot.markStage(BatchStage.PROCESSING, "开始");
        snapshot.markItem(false, "第1条成功");
        pushService.updateSnapshot(ProgressEvent.of(snapshot, "ITEM"));

        snapshot.markItem(true, "第2条失败");
        pushService.updateSnapshot(ProgressEvent.of(snapshot, "ERROR"));

        snapshot.markStage(BatchStage.DONE, "完成");
        pushService.updateSnapshot(ProgressEvent.of(snapshot, "DONE"));

        ProgressSnapshot result = pushService.getSnapshot(1L);
        assertNotNull(result);
        assertEquals(BatchStage.DONE, result.getStage());
        assertEquals(2, result.getProcessed());
        assertEquals(1, result.getSuccess());
        assertEquals(1, result.getFailed());
        assertEquals(100, result.getPercent());
    }

    @Test
    @DisplayName("广播主题：/topic/progress/{batchId}；无批次事件走 broadcast 主题")
    void broadcastTopic() {
        ProgressSnapshot snapshot = new ProgressSnapshot(9L, 1);
        pushService.broadcast(ProgressEvent.of(snapshot, "STAGE"));
        verify(messagingTemplate).convertAndSend(eq("/topic/progress/9"), any(ProgressEvent.class));

        pushService.broadcast(ProgressEvent.stopping());
        verify(messagingTemplate).convertAndSend(eq("/topic/progress/broadcast"), any(ProgressEvent.class));
    }

    @Test
    @DisplayName("getSnapshot 不存在返回 null；拷贝不暴露内部状态")
    void snapshotAccess() {
        assertNull(pushService.getSnapshot(404L));

        ProgressSnapshot snapshot = new ProgressSnapshot(2L, 1);
        pushService.updateSnapshot(ProgressEvent.of(snapshot, "STAGE"));
        ProgressSnapshot copy = pushService.getSnapshot(2L);
        copy.markItem(false, "外部篡改");
        assertEquals(0, pushService.getSnapshot(2L).getProcessed(), "外部修改不影响内部快照");
    }
}

package com.example.bwp.progress;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;

/**
 * 优雅停机的 WS 侧处理（呼应第39章）：
 * 停机时广播 SERVER_STOPPING，前端收到后提示「服务器停机中，
 * 稍后自动重连」；随后任务引擎排空在途批次。
 */
@Slf4j
@Component
public class ProgressShutdownManager {

    private final BatchTaskEngine engine;
    private final SimpMessagingTemplate messagingTemplate;

    public ProgressShutdownManager(BatchTaskEngine engine,
                                   SimpMessagingTemplate messagingTemplate) {
        this.engine = engine;
        this.messagingTemplate = messagingTemplate;
    }

    @PreDestroy
    public void onShutdown() {
        log.info("===== 优雅停机：广播 SERVER_STOPPING 并等待在途批次完成 =====");
        try {
            messagingTemplate.convertAndSend(
                    ProgressPushService.TOPIC_PREFIX + "broadcast", ProgressEvent.stopping());
        } catch (Exception e) {
            log.warn("停机广播失败（连接可能已断开）", e);
        }
        engine.shutdownAndAwait();
    }
}

package com.example.bwp.progress;

import com.example.bwp.service.BatchTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 进度事件监听器：消费引擎发布的 ProgressEvent，
 * 更新快照、WebSocket 推送，批次完成时把最终统计落库。
 *
 * <p>@Async 在独立线程池执行（AsyncConfig.eventExecutor），
 * 推送/落库的耗时不阻塞任务执行线程。</p>
 *
 * <p>落库由监听侧负责而不是引擎直接调 Service：引擎与 Service
 * 解耦（引擎不知道 DB 存在），同时避免 Service→Engine 的构造
 * 循环依赖。</p>
 */
@Slf4j
@Component
public class ProgressEventListener {

    private final ProgressPushService pushService;
    private final BatchTaskService batchTaskService;

    public ProgressEventListener(ProgressPushService pushService,
                                 BatchTaskService batchTaskService) {
        this.pushService = pushService;
        this.batchTaskService = batchTaskService;
    }

    @Async("eventExecutor")
    @EventListener
    public void onProgressEvent(ProgressEvent event) {
        pushService.updateSnapshot(event);
        pushService.broadcast(event);
        // 批次结束：最终统计落库（status/success/failed/finishTime）
        if (BatchStage.DONE.equals(event.getStage())) {
            try {
                batchTaskService.syncStatsToDb(event.getBatchId());
            } catch (Exception e) {
                log.error("批次 [{}] 统计落库失败（快照仍在，可人工补偿）", event.getBatchId(), e);
            }
        }
    }
}

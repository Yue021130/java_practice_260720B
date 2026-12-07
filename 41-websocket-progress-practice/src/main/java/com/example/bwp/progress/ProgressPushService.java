package com.example.bwp.progress;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进度推送服务：快照缓存 + STOMP 广播。
 *
 * <p>快照与事件同源（都由事件驱动），REST 快照接口返回的永远是
 * 事件流里最新状态——前端「先拉快照再订阅增量」因此不会出现
 * 快照比增量新的乱序。</p>
 *
 * <p>集群边界：广播走内存 SimpMessagingTemplate，仅覆盖本实例
 * 连接。多实例部署需把 broadcast 换成 Redis pub/sub 转发
 * （八股，本章单机演示不展开）。</p>
 */
@Slf4j
@Service
public class ProgressPushService {

    /** STOMP 订阅前缀，客户端 SUBSCRIBE /topic/progress/{batchId} */
    public static final String TOPIC_PREFIX = "/topic/progress/";

    private final SimpMessagingTemplate messagingTemplate;
    private final Map<Long, ProgressSnapshot> snapshotMap = new ConcurrentHashMap<>();

    public ProgressPushService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** 事件驱动更新快照（由 ProgressEventListener 调用） */
    public void updateSnapshot(ProgressEvent event) {
        if (event.getBatchId() == null) {
            return; // SERVER_STOPPING 等无批次事件
        }
        ProgressSnapshot snapshot = snapshotMap.computeIfAbsent(
                event.getBatchId(), id -> new ProgressSnapshot(id, event.getTotal()));
        applyEvent(snapshot, event);
        // 完成的批次快照保留，供历史页回看；生产可加 TTL 清理
    }

    /** 广播事件到该批次的订阅主题 */
    public void broadcast(ProgressEvent event) {
        if (event.getBatchId() == null) {
            // 全局事件（如停机广播）发到公共主题
            messagingTemplate.convertAndSend(TOPIC_PREFIX + "broadcast", event);
            return;
        }
        messagingTemplate.convertAndSend(TOPIC_PREFIX + event.getBatchId(), event);
    }

    /** REST 快照接口（断线补偿用） */
    public ProgressSnapshot getSnapshot(Long batchId) {
        ProgressSnapshot snapshot = snapshotMap.get(batchId);
        return snapshot == null ? null : snapshot.copy();
    }

    /** 用事件字段刷新快照（引擎每条事件对应一次 markItem/markStage） */
    private void applyEvent(ProgressSnapshot snapshot, ProgressEvent event) {
        if ("STAGE".equals(event.getType()) || "DONE".equals(event.getType())) {
            snapshot.markStage(event.getStage(), event.getMessage());
        } else {
            // ITEM / ERROR：一条事件 = 一条记录
            snapshot.markItem("ERROR".equals(event.getType()), event.getMessage());
        }
    }
}

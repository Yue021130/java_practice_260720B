package com.example.bwp.progress;

import lombok.Value;

/**
 * 进度事件：引擎发布、监听器消费后通过 WebSocket 推送。
 *
 * <p>type 取值：STAGE（阶段切换）/ ITEM（单条成功）/ ERROR（单条失败）
 * / DONE（批次完成）/ SERVER_STOPPING（优雅停机广播）。</p>
 */
@Value
public class ProgressEvent {

    Long batchId;
    String type;
    String stage;
    /** 批次总量（快照重建需要，事件里必须带） */
    int total;
    int processed;
    int success;
    int failed;
    int percent;
    String message;
    long timestamp;

    public static ProgressEvent of(ProgressSnapshot snapshot, String type) {
        return new ProgressEvent(snapshot.getBatchId(), type, snapshot.getStage(),
                snapshot.getTotal(), snapshot.getProcessed(), snapshot.getSuccess(),
                snapshot.getFailed(), snapshot.getPercent(), snapshot.getMessage(),
                System.currentTimeMillis());
    }

    /** 停机广播（无批次上下文） */
    public static ProgressEvent stopping() {
        return new ProgressEvent(null, "SERVER_STOPPING", null, 0, 0, 0, 0, 0,
                "服务器正在优雅停机，连接即将断开", System.currentTimeMillis());
    }
}

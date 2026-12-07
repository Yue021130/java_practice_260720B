package com.example.bwp.progress;

import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 批次进度快照：某一时刻批次的整体进度。
 *
 * <p>REST 快照接口与 WS 事件共用同一模型——前端「先拉快照再订阅增量」
 * 的断线补偿依赖两者字段一致。</p>
 */
@Getter
public class ProgressSnapshot {

    private final Long batchId;
    private volatile String stage;
    private final int total;
    private volatile int processed;
    private volatile int success;
    private volatile int failed;
    private volatile String message;
    private volatile LocalDateTime updateTime;

    public ProgressSnapshot(Long batchId, int total) {
        this.batchId = batchId;
        this.total = total;
        this.stage = BatchStage.VALIDATING;
        this.message = "已提交，等待执行";
        this.updateTime = LocalDateTime.now();
    }

    /** 0~100；total 为 0 时返回 0 防除零 */
    public int getPercent() {
        return total == 0 ? 0 : (processed * 100) / total;
    }

    public void markStage(String stage, String message) {
        this.stage = stage;
        this.message = message;
        this.updateTime = LocalDateTime.now();
    }

    public void markItem(boolean fail, String message) {
        this.processed++;
        if (fail) {
            this.failed++;
        } else {
            this.success++;
        }
        this.message = message;
        this.updateTime = LocalDateTime.now();
    }

    public boolean isFinished() {
        return BatchStage.DONE.equals(stage);
    }

    /** 防御性拷贝（对外暴露用，防止外部改内部状态） */
    public ProgressSnapshot copy() {
        ProgressSnapshot copy = new ProgressSnapshot(batchId, total);
        copy.stage = stage;
        copy.processed = processed;
        copy.success = success;
        copy.failed = failed;
        copy.message = message;
        copy.updateTime = updateTime;
        return copy;
    }
}

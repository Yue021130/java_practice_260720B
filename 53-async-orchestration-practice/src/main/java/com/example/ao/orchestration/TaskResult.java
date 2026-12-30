package com.example.ao.orchestration;

import lombok.Value;

import java.time.LocalDateTime;

/**
 * 单任务执行结果：状态 + 耗时 + 失败原因。
 */
@Value
public class TaskResult {

    String name;
    /** SUCCESS / FAILED / TIMEOUT */
    String status;
    long costMs;
    String error;
    LocalDateTime startedAt;

    public static TaskResult ok(String name, long costMs) {
        return new TaskResult(name, "SUCCESS", costMs, null, LocalDateTime.now());
    }

    public static TaskResult fail(String name, long costMs, String error) {
        return new TaskResult(name, "FAILED", costMs, error, LocalDateTime.now());
    }

    public static TaskResult timeout(String name, long costMs) {
        return new TaskResult(name, "TIMEOUT", costMs, "超过单任务超时阈值", LocalDateTime.now());
    }
}

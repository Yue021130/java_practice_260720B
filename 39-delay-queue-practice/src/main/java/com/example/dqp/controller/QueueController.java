package com.example.dqp.controller;

import com.example.dqp.common.Result;
import com.example.dqp.delay.DelayQueueConsumer;
import com.example.dqp.delay.OrderCancelWorker;
import com.example.dqp.delay.RedisDelayQueue;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 延迟队列监控与运维接口。
 */
@Tag(name = "延迟队列")
@RestController
@RequestMapping("/api/queue")
public class QueueController {

    private final RedisDelayQueue delayQueue;
    private final OrderCancelWorker worker;
    private final DelayQueueConsumer consumer;

    public QueueController(RedisDelayQueue delayQueue,
                           OrderCancelWorker worker,
                           DelayQueueConsumer consumer) {
        this.delayQueue = delayQueue;
        this.worker = worker;
        this.consumer = consumer;
    }

    @Operation(summary = "队列运行状态")
    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        Map<String, Object> map = new HashMap<>();
        map.put("pending", delayQueue.pendingCount());   // ZSET 待消费数
        map.put("submitted", worker.getSubmitted());     // 已提交取消任务
        map.put("completed", worker.getCompleted());     // 已完成取消任务
        map.put("running", consumer.isRunning());        // 消费是否运行中
        return Result.ok(map);
    }

    @Operation(summary = "暂停消费（到期消息堆积，恢复后补消费）")
    @PostMapping("/pause")
    public Result<String> pause() {
        consumer.pause();
        return Result.ok("已暂停");
    }

    @Operation(summary = "恢复消费")
    @PostMapping("/resume")
    public Result<String> resume() {
        consumer.resume();
        return Result.ok("已恢复");
    }
}

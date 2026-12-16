package com.example.bps.controller;

import com.example.bps.common.Result;
import com.example.bps.push.PushProgress;
import com.example.bps.push.PushService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 批量推送接口：分片推送（推荐）/ naive 对照 / 进度轮询 / 数据生成。
 */
@Tag(name = "批量推送")
@RestController
@RequestMapping("/api/push")
public class PushController {

    private final PushService pushService;
    private final Map<String, AtomicInteger> genProgress = new ConcurrentHashMap<>();

    public PushController(PushService pushService) {
        this.pushService = pushService;
    }

    @Operation(summary = "分片推送（推荐）：范围切片 + 有界线程池 + 限速")
    @PostMapping("/sharded")
    public Result<String> pushSharded(@RequestParam(defaultValue = "系统公告") String title,
                                      @RequestParam(defaultValue = "2000") long shardSize,
                                      @RequestParam(defaultValue = "500") int rateLimit) {
        return Result.ok(pushService.pushSharded(title, shardSize, rateLimit));
    }

    @Operation(summary = "全量加载推送（反面教材）：内存 O(总量)，有保护上限")
    @PostMapping("/naive")
    public Result<PushService.NaiveResult> pushNaive(
            @RequestParam(defaultValue = "系统公告") String title,
            @RequestParam(defaultValue = "20000") long cap) {
        return Result.ok(pushService.pushNaive(title, cap));
    }

    @Operation(summary = "推送进度")
    @GetMapping("/progress")
    public Result<PushProgress.Snapshot> progress() {
        return Result.ok(pushService.progress());
    }

    @Operation(summary = "生成推送目标用户（分批插入）")
    @PostMapping("/generate-users")
    public Result<String> generateUsers(@RequestParam(defaultValue = "100000") int count) {
        String jobId = "gen-" + System.currentTimeMillis();
        AtomicInteger progress = new AtomicInteger();
        genProgress.put(jobId, progress);
        new Thread(() -> {
            try {
                pushService.generateUsers(count, p -> progress.set(p));
            } finally {
                genProgress.put(jobId + "-done", progress);
            }
        }, "user-generator").start();
        return Result.ok(jobId);
    }

    @Operation(summary = "用户生成进度")
    @GetMapping("/generate-users/progress")
    public Result<Map<String, Integer>> generateProgress(@RequestParam String jobId) {
        AtomicInteger current = genProgress.get(jobId);
        Map<String, Integer> map = new ConcurrentHashMap<>();
        if (current != null) {
            map.put("inserted", current.get());
            map.put("finished", genProgress.containsKey(jobId + "-done") ? 1 : 0);
        }
        return Result.ok(map);
    }
}

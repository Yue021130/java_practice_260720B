package com.example.jsl.controller;

import com.example.jsl.common.Result;
import com.example.jsl.logging.LogDemoService;
import com.example.jsl.logging.LogQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 日志实验室接口：产生演示日志 / 检索 / 格式对照。
 */
@Tag(name = "日志实验室")
@RestController
@RequestMapping("/api/log")
public class LogLabController {

    private final LogDemoService demoService;
    private final LogQueryService queryService;

    public LogLabController(LogDemoService demoService, LogQueryService queryService) {
        this.demoService = demoService;
        this.queryService = queryService;
    }

    @Operation(summary = "产生普通业务日志")
    @PostMapping("/demo/plain")
    public Result<String> plain() {
        demoService.plainBusiness();
        return Result.ok("已产生（控制台可见；structured 模式同时写入 logs/app.json）");
    }

    @Operation(summary = "产生带链路日志（MDC traceId/userId），返回 traceId 供检索")
    @PostMapping("/demo/mdc")
    public Result<String> mdc() {
        return Result.ok(demoService.withMdc());
    }

    @Operation(summary = "产生带业务字段日志（StructuredArguments）")
    @PostMapping("/demo/fields")
    public Result<String> fields() {
        demoService.withBusinessFields();
        return Result.ok("已产生：order_id/amount/pay_channel 是独立 JSON 字段，可按字段检索");
    }

    @Operation(summary = "产生异常日志（验证 stack_trace 单字段）")
    @PostMapping("/demo/exception")
    public Result<String> exception() {
        demoService.withException();
        return Result.ok("已产生：多行异常栈在 JSON 里是单个 stack_trace 字段");
    }

    @Operation(summary = "检索日志（模拟 ELK 按字段查询；与逻辑）")
    @GetMapping("/query")
    public Result<List<LogQueryService.LogEntry>> query(
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String traceId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "50") int limit) throws IOException {
        return Result.ok(queryService.query(level, traceId, keyword, limit));
    }

    @Operation(summary = "文本 vs JSON 同一条日志的对照")
    @GetMapping("/compare")
    public Result<Map<String, String>> compare() {
        Map<String, String> map = new HashMap<>();
        map.put("text", demoService.textForm());
        map.put("json", demoService.jsonForm());
        return Result.ok(map);
    }
}

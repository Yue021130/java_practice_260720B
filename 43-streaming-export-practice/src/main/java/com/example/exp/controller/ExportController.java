package com.example.exp.controller;

import com.example.exp.common.Result;
import com.example.exp.export.ExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 导出实验室：三种方式对照 + 数据生成 + 统计。
 *
 * <p>流式接口直接把 OutputStream 传给服务层边查边写——
 * 响应头先下发（200 + Content-Disposition），连接保持到导出结束；
 * 这就是背压的物理基础：客户端读得慢，服务端写得慢，DB 拉得慢。</p>
 */
@Tag(name = "导出实验室")
@RestController
@RequestMapping("/api/export")
public class ExportController {

    private final ExportService exportService;

    /** 数据生成进度（内存态；演示环境够用） */
    private final Map<String, AtomicInteger> generateProgress = new ConcurrentHashMap<>();

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    @Operation(summary = "游标流式导出（推荐）：内存恒定，边查边写")
    @GetMapping("/stream")
    public void streamExport(HttpServletResponse response) throws IOException {
        prepareCsvResponse(response, "orders-stream.csv");
        OutputStream out = response.getOutputStream();
        exportService.streamExport(out);
        out.flush();
    }

    @Operation(summary = "分页循环导出（对照）：深分页越翻越慢")
    @GetMapping("/paged")
    public void pagedExport(HttpServletResponse response) throws IOException {
        prepareCsvResponse(response, "orders-paged.csv");
        OutputStream out = response.getOutputStream();
        exportService.pagedExport(out);
        out.flush();
    }

    @Operation(summary = "全量导出（反面教材）：有 5 万行保护上限")
    @GetMapping("/naive")
    public void naiveExport(HttpServletResponse response) throws IOException {
        prepareCsvResponse(response, "orders-naive.csv");
        OutputStream out = response.getOutputStream();
        exportService.naiveExport(out);
        out.flush();
    }

    @Operation(summary = "生成测试数据（分批插入）")
    @PostMapping("/generate")
    public Result<String> generate(@RequestParam(defaultValue = "10000") int count,
                                   @RequestParam(defaultValue = "admin") String username) {
        String jobId = "gen-" + System.currentTimeMillis();
        AtomicInteger progress = new AtomicInteger();
        generateProgress.put(jobId, progress);
        // 异步生成，进度可轮询；量大时防止 HTTP 超时
        new Thread(() -> {
            try {
                exportService.generate(count, username, p -> progress.set(p));
            } finally {
                // 完成后保留进度值，前端看到 count/count 即知结束
                generateProgress.put(jobId + "-done", progress);
            }
        }, "data-generator").start();
        return Result.ok(jobId);
    }

    @Operation(summary = "数据生成进度")
    @GetMapping("/generate/progress")
    public Result<Map<String, Integer>> generateProgress(@RequestParam String jobId) {
        AtomicInteger current = generateProgress.get(jobId);
        Map<String, Integer> map = new ConcurrentHashMap<>();
        if (current != null) {
            map.put("inserted", current.get());
            map.put("finished", generateProgress.containsKey(jobId + "-done") ? 1 : 0);
        }
        return Result.ok(map);
    }

    @Operation(summary = "三种方式最近一次导出的耗时/峰值内存对比")
    @GetMapping("/stats")
    public Result<ExportService.ExportStats> stats() {
        return Result.ok(exportService.stats());
    }

    private void prepareCsvResponse(HttpServletResponse response, String filename) {
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition",
                "attachment; filename=" + URLEncoder.encode(filename, StandardCharsets.UTF_8));
        // 流式导出期间连接长期占用：拉长超时（servlet/网关层另配）
        response.setHeader("X-Accel-Buffering", "no"); // 禁用 Nginx 缓冲（如有）
    }
}

package com.example.alg.controller;

import com.example.alg.common.Result;
import com.example.alg.lab.BenchmarkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 压测接口：同一业务在 sync/async 两种 profile 下的吞吐对照。
 *
 * <p>注意（如实）：压测从应用内线程池直接调业务方法，不经 Tomcat/
 * HTTP——结论只反映<strong>日志路径开销差异</strong>，不含网络层。
 * 生产级压测应打真实接口（JMeter/wrk）。</p>
 */
@Tag(name = "日志压测实验室")
@RestController
@RequestMapping("/api/lab")
public class LabController {

    private final BenchmarkService benchmarkService;
    private final String activeProfile;

    public LabController(BenchmarkService benchmarkService,
                         @Value("${spring.profiles.active:sync}") String activeProfile) {
        this.benchmarkService = benchmarkService;
        this.activeProfile = activeProfile;
    }

    @Operation(summary = "压测：并发调业务方法，统计 TPS/耗时/P95")
    @PostMapping("/benchmark")
    public Result<BenchmarkService.BenchmarkResult> benchmark(
            @RequestParam(defaultValue = "50") int threads,
            @RequestParam(defaultValue = "10") int logLines,
            @RequestParam(defaultValue = "5") long workMs) {
        return Result.ok(benchmarkService.run(activeProfile, threads, logLines, workMs));
    }

    @Operation(summary = "当前日志模式（sync/async）")
    @GetMapping("/mode")
    public Result<Map<String, Object>> mode() {
        Map<String, Object> map = new HashMap<>();
        map.put("profile", activeProfile);
        map.put("tip", "async".equals(activeProfile)
                ? "异步模式：业务线程只入队，写盘由后台线程承担"
                : "同步模式：业务线程直接写文件——对照用 -Dspring.profiles.active=async 重启");
        return Result.ok(map);
    }
}

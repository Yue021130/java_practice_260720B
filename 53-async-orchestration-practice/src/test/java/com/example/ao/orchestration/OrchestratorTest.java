package com.example.ao.orchestration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 编排引擎单测：全成功 / 关键失败补偿 / 非关键失败不回滚 / 超时 / 补偿逆序。
 */
class OrchestratorTest {

    private CompensationRegistry compensationRegistry;
    private Orchestrator orchestrator;
    private List<String> compensationCalls;

    @BeforeEach
    void setUp() {
        compensationRegistry = new CompensationRegistry();
        orchestrator = new Orchestrator(Executors.newFixedThreadPool(4), compensationRegistry);
        compensationCalls = new ArrayList<>();
    }

    private TaskSpec task(String name, boolean critical, long timeoutMs) {
        return task(name, critical, timeoutMs, false, 0);
    }

    private TaskSpec task(String name, boolean critical, long timeoutMs, boolean fail, long delayMs) {
        return TaskSpec.builder()
                .name(name).critical(critical).timeoutMs(timeoutMs)
                .injectFailure(fail).injectDelayMs(delayMs).build();
    }

    private Orchestrator.OrchestrationResult run(List<TaskSpec> tasks, Orchestrator.TaskWorker worker) {
        return orchestrator.run(tasks, worker);
    }

    @Test
    @DisplayName("全部成功：CONFIRMED，无补偿")
    void allSuccess() {
        List<TaskSpec> tasks = Arrays.asList(
                task("coupon", true, 1000), task("points", true, 1000), task("notify", false, 500));

        Orchestrator.OrchestrationResult result = run(tasks, name -> { });

        assertEquals("CONFIRMED", result.getVerdict());
        assertEquals(3, result.getResults().size());
        assertTrue(result.getCompensationLog().isEmpty(), "无补偿动作");
        result.getResults().forEach(r -> assertEquals("SUCCESS", r.getStatus()));
    }

    @Test
    @DisplayName("关键任务失败（券）：ROLLED_BACK，已成功的兄弟任务被逆序补偿")
    void criticalFailureRollsBack() {
        compensationRegistry.register("coupon", () -> compensationCalls.add("coupon-undo"));
        compensationRegistry.register("points", () -> compensationCalls.add("points-undo"));

        List<TaskSpec> tasks = Arrays.asList(
                task("coupon", true, 1000, true, 0),   // 券失败
                task("points", true, 1000),            // 积分成功
                task("notify", false, 500));

        Orchestrator.OrchestrationResult result = run(tasks, name -> { });

        assertEquals("ROLLED_BACK", result.getVerdict());
        assertEquals(Arrays.asList("points-undo"), compensationCalls,
                "券失败了不需要撤券；积分成功了要撤积分（逆序）");
        assertEquals("FAILED", result.getResults().get(0).getStatus());
        assertEquals("SUCCESS", result.getResults().get(1).getStatus());
    }

    @Test
    @DisplayName("非关键任务失败（通知）：CONFIRMED 不回滚（生产分级原则）")
    void nonCriticalFailureNoRollback() {
        List<TaskSpec> tasks = Arrays.asList(
                task("coupon", true, 1000),
                task("points", true, 1000),
                task("notify", false, 500, true, 0)); // 通知失败

        Orchestrator.OrchestrationResult result = run(tasks, name -> { });

        assertEquals("CONFIRMED", result.getVerdict(), "通知失败不撤单");
        assertTrue(result.getCompensationLog().isEmpty());
        assertEquals("FAILED", result.getResults().get(2).getStatus());
    }

    @Test
    @DisplayName("超时：任务超 orTimeout → TIMEOUT 状态，按失败处理")
    void timeoutHandling() {
        List<TaskSpec> tasks = Arrays.asList(
                task("coupon", true, 1000),
                task("notify", false, 50, false, 2000)); // 通知 2000ms > 50ms 超时

        Orchestrator.OrchestrationResult result = run(tasks, name -> { });

        assertEquals("CONFIRMED", result.getVerdict());
        assertEquals("TIMEOUT", result.getResults().get(1).getStatus());
    }

    @Test
    @DisplayName("补偿逆序：两个都成功后第三个关键失败 → 补偿按逆序（后成功的先撤）")
    void compensationReverseOrder() {
        compensationRegistry.register("coupon", () -> compensationCalls.add("coupon-undo"));
        compensationRegistry.register("points", () -> compensationCalls.add("points-undo"));

        List<TaskSpec> tasks = Arrays.asList(
                task("coupon", true, 1000),
                task("points", true, 1000),
                task("settle", true, 1000, true, 0)); // 结算失败

        Orchestrator.OrchestrationResult result = run(tasks, name -> { });

        assertEquals("ROLLED_BACK", result.getVerdict());
        assertEquals(Arrays.asList("points-undo", "coupon-undo"), compensationCalls,
                "补偿逆序：后发成功的先撤");
    }
}

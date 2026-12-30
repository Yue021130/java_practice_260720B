package com.example.ao.orchestration;

import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 编排引擎：allOf 并行 + orTimeout 超时 + Saga 逆序补偿。
 *
 * <p>执行模型：</p>
 * <ol>
 *   <li>每个任务跑在编排线程池，返回 CompletableFuture&lt;TaskResult&gt;；</li>
 *   <li>超时用 orTimeout 包裹——超时不取消任务（它可能还在跑），
 *   只让等待方提前失败；真实取消要任务体响应中断，见八股；</li>
 *   <li>allOf 等全部完成/失败；关键任务失败触发补偿：按已完成
 *   关键任务的<strong>逆序</strong>执行补偿动作；</li>
 *   <li>非关键任务失败只记结果不补偿——发通知失败不撤单。</li>
 * </ol>
 */
@Slf4j
@Component
public class Orchestrator {

    private final Executor orchestratorExecutor;
    private final CompensationRegistry compensationRegistry;

    public Orchestrator(Executor orchestratorExecutor, CompensationRegistry compensationRegistry) {
        this.orchestratorExecutor = orchestratorExecutor;
        this.compensationRegistry = compensationRegistry;
    }

    /**
     * 执行一组任务的编排。
     *
     * @param tasks  任务列表（同阶段并行执行）
     * @param worker 任务名 → 实际执行动作（返回 TaskResult；抛异常转 FAILED）
     * @return 编排结果：各任务结果 + 整体结论 + 补偿记录
     */
    public OrchestrationResult run(List<TaskSpec> tasks, TaskWorker worker) {
        // 并行启动全部任务
        List<CompletableFuture<TaskResult>> futures = new ArrayList<>();
        for (TaskSpec spec : tasks) {
            CompletableFuture<TaskResult> future = CompletableFuture
                    .supplyAsync(() -> runTask(spec, worker), orchestratorExecutor)
                    // 超时：等待方提前失败，任务本身可能还在跑（orTimeout 不取消）
                    .orTimeout(Math.max(spec.getTimeoutMs(), 1), TimeUnit.MILLISECONDS)
                    .exceptionally(ex -> toFailureResult(spec, ex));
            futures.add(future);
        }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        List<TaskResult> results = new ArrayList<>();
        List<String> compensationLog = new ArrayList<>();
        boolean criticalFailed = false;
        for (int i = 0; i < tasks.size(); i++) {
            TaskResult result = futures.get(i).join();
            results.add(result);
            TaskSpec spec = tasks.get(i);
            if (!"SUCCESS".equals(result.getStatus()) && spec.isCritical()) {
                criticalFailed = true;
            }
        }

        if (criticalFailed) {
            // Saga 逆序补偿：后发成功的关键任务先撤
            List<TaskSpec> succeeded = new ArrayList<>();
            for (int i = 0; i < tasks.size(); i++) {
                if (tasks.get(i).isCritical()
                        && "SUCCESS".equals(results.get(i).getStatus())) {
                    succeeded.add(tasks.get(i));
                }
            }
            Collections.reverse(succeeded);
            for (TaskSpec spec : succeeded) {
                Runnable compensation = compensationRegistry.get(spec.getName());
                if (compensation != null) {
                    try {
                        compensation.run();
                        compensationLog.add("补偿成功：" + spec.getName());
                    } catch (Exception e) {
                        compensationLog.add("补偿失败：" + spec.getName() + " → " + e.getMessage());
                        log.error("补偿 [{}] 失败", spec.getName(), e);
                    }
                }
            }
        }

        String verdict = criticalFailed ? "ROLLED_BACK" : "CONFIRMED";
        return new OrchestrationResult(results, verdict, compensationLog);
    }

    private TaskResult runTask(TaskSpec spec, TaskWorker worker) {
        long start = System.currentTimeMillis();
        try {
            if (spec.getInjectDelayMs() > 0) {
                Thread.sleep(spec.getInjectDelayMs());
            }
            if (spec.isInjectFailure()) {
                throw new IllegalStateException("注入失败演示：" + spec.getName());
            }
            worker.work(spec.getName());
            return TaskResult.ok(spec.getName(), System.currentTimeMillis() - start);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return TaskResult.fail(spec.getName(), System.currentTimeMillis() - start, "中断");
        } catch (Exception e) {
            return TaskResult.fail(spec.getName(), System.currentTimeMillis() - start, e.getMessage());
        }
    }

    private TaskResult toFailureResult(TaskSpec spec, Throwable ex) {
        if (ex instanceof TimeoutException || (ex.getCause() instanceof TimeoutException)) {
            return TaskResult.timeout(spec.getName(), spec.getTimeoutMs());
        }
        String msg = ex instanceof ExecutionException ? ex.getCause().getMessage() : ex.getMessage();
        return TaskResult.fail(spec.getName(), spec.getTimeoutMs(), msg);
    }

    /** 任务执行者接口：引擎只认名字，业务动作由业务层实现 */
    @FunctionalInterface
    public interface TaskWorker {
        void work(String taskName) throws Exception;
    }

    @Value
    public static class OrchestrationResult {
        List<TaskResult> results;
        /** CONFIRMED / ROLLED_BACK */
        String verdict;
        List<String> compensationLog;
    }
}

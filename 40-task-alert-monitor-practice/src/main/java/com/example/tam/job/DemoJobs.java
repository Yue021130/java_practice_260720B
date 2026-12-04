package com.example.tam.job;

import com.example.tam.monitor.TaskMonitor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 演示任务集：三个任务三种性格，覆盖监控看板的各种状态。
 *
 * <p>所有任务都经 TaskMonitor.execute 包装——这是任务接入
 * 监控的唯一方式，也是代码评审红线。</p>
 */
@Slf4j
@Component
public class DemoJobs {

    private final TaskMonitor taskMonitor;

    public DemoJobs(TaskMonitor taskMonitor) {
        this.taskMonitor = taskMonitor;
    }

    /** 稳定任务：永远成功，看板的「健康基线」 */
    @Scheduled(fixedDelay = 30_000, initialDelay = 5_000)
    public void orderStatsJob() {
        taskMonitor.execute("orderStatsJob", () -> {
            log.info("订单统计任务运行中");
            sleep(80);
        });
    }

    /** 不稳定任务：随机失败约 50%，用于触发连续失败/成功率告警 */
    @Scheduled(fixedDelay = 45_000, initialDelay = 10_000)
    public void dataSyncJob() {
        taskMonitor.execute("dataSyncJob", () -> {
            if (Math.random() < 0.5) {
                throw new IllegalStateException("模拟下游接口超时");
            }
            log.info("数据同步完成");
        });
    }

    /** 慢任务：偶发高耗时，用于观察耗时指标 */
    @Scheduled(fixedDelay = 60_000, initialDelay = 15_000)
    public void reportJob() {
        taskMonitor.execute("reportJob", () -> {
            sleep(Math.random() < 0.3 ? 2_000 : 200);
            log.info("报表生成完成");
        });
    }

    private void sleep(long ms) {
        try {
            TimeUnit.MILLISECONDS.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

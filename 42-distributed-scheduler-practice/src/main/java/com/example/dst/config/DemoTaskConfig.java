package com.example.dst.config;

import com.example.dst.schedule.TaskRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.util.concurrent.TimeUnit;

/**
 * 演示任务注册：业务逻辑只注册到 TaskRegistry，
 * 锁/调度/日志全部由 DynamicScheduler 模板统一处理。
 */
@Slf4j
@Configuration
public class DemoTaskConfig {

    private final TaskRegistry taskRegistry;

    public DemoTaskConfig(TaskRegistry taskRegistry) {
        this.taskRegistry = taskRegistry;
    }

    @PostConstruct
    public void register() {
        taskRegistry.register("orderSyncTask", () -> {
            log.info("订单同步任务运行中");
            sleep(2000);
        });
        taskRegistry.register("reportTask", () -> {
            log.info("报表生成任务运行中");
            sleep(1000);
        });
        taskRegistry.register("stockCheckTask", () -> {
            if (Math.random() < 0.5) {
                throw new IllegalStateException("库存核对失败：模拟下游超时");
            }
            log.info("库存核对完成");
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

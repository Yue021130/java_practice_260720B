package com.example.dst.schedule;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务注册表：任务名 → 业务逻辑 Runnable。
 *
 * <p>调度器（DynamicScheduler）只认识名字与 cron，不认识业务；
 * 业务逻辑在启动时注册进来——新增任务 = 注册 Runnable + 插库一行，
 * 调度代码零改动。</p>
 */
@Component
public class TaskRegistry {

    private final Map<String, Runnable> tasks = new ConcurrentHashMap<>();

    public void register(String taskName, Runnable task) {
        tasks.put(taskName, task);
    }

    public Runnable get(String taskName) {
        return tasks.get(taskName);
    }
}

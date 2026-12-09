package com.example.dst.schedule;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.dst.entity.ScheduledTask;
import com.example.dst.entity.TaskRunLog;
import com.example.dst.lock.DistributedLock;
import com.example.dst.mapper.ScheduledTaskMapper;
import com.example.dst.mapper.TaskRunLogMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 动态调度器：DB 驱动 cron + 分布式锁执行模板 + 租约故障转移。
 *
 * <p>三大主题落点：</p>
 * <ol>
 *   <li>动态 Cron：任务定义（含 cron 表达式）存 scheduled_task 表，
 *   Trigger 每次触发前重查表达式计算下次时间——改库即生效，无需
 *   cancel/reschedule，也无需重启。表达式非法时本次调度停止并告警，
 *   修正后 refresh 复活；</li>
 *   <li>分布式锁：每次执行前抢锁（lock:task:{name}，value=实例标识+UUID，
 *   租约 30s），抢到才执行——多实例部署同一任务只有一个实例跑；
 *   抢不到记 SKIPPED_BY_LOCK；</li>
 *   <li>故障转移：持锁实例崩溃 → 租约 30s 到期 → 其他实例下个周期
 *   自然抢到锁接管。租约 + 抢占就是完整方案，不需要心跳协议
 *   （心跳是租约机制的一种实现方式，不是必需品）。</li>
 * </ol>
 */
@Slf4j
@Component
public class DynamicScheduler {

    /** 锁租约：必须大于任务最长执行时间 */
    private static final long LOCK_LEASE_MS = 30_000;

    private final ScheduledTaskMapper scheduledTaskMapper;
    private final TaskRunLogMapper taskRunLogMapper;
    private final TaskRegistry taskRegistry;
    private final DistributedLock lock;

    private final ThreadPoolTaskScheduler taskScheduler;
    private final org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor manualExecutor;
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();
    private final String instanceId = resolveInstanceId();

    public DynamicScheduler(ScheduledTaskMapper scheduledTaskMapper,
                            TaskRunLogMapper taskRunLogMapper,
                            TaskRegistry taskRegistry,
                            DistributedLock lock) {
        this.scheduledTaskMapper = scheduledTaskMapper;
        this.taskRunLogMapper = taskRunLogMapper;
        this.taskRegistry = taskRegistry;
        this.lock = lock;

        taskScheduler = new ThreadPoolTaskScheduler();
        taskScheduler.setPoolSize(4);
        taskScheduler.setThreadNamePrefix("dyn-task-");
        taskScheduler.setWaitForTasksToCompleteOnShutdown(true);
        taskScheduler.setAwaitTerminationSeconds(20);
        taskScheduler.initialize();

        manualExecutor = new org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor();
        manualExecutor.setCorePoolSize(2);
        manualExecutor.setMaxPoolSize(4);
        manualExecutor.setQueueCapacity(50);
        manualExecutor.setThreadNamePrefix("manual-task-");
        manualExecutor.setWaitForTasksToCompleteOnShutdown(true);
        manualExecutor.setAwaitTerminationSeconds(10);
        manualExecutor.initialize();
    }

    @PostConstruct
    public void init() {
        scheduledTaskMapper.selectList(
                        new LambdaQueryWrapper<ScheduledTask>().eq(ScheduledTask::getEnabled, 1))
                .forEach(task -> schedule(task.getTaskName()));
        log.info("动态调度器初始化完成，实例 [{}]，已注册 {} 个任务", instanceId, futures.size());
    }

    /** 任务触发入口：Trigger 每次重查 cron，实现动态生效 */
    private void schedule(String taskName) {
        cancel(taskName);
        Trigger trigger = triggerContext -> {
            ScheduledTask task = findTask(taskName);
            // 任务被停用/删除：返回 null 停止调度（不抛异常）
            if (task == null || task.getEnabled() == null || task.getEnabled() != 1) {
                return null;
            }
            try {
                return new CronTrigger(task.getCronExpression()).nextExecutionTime(triggerContext);
            } catch (IllegalArgumentException e) {
                log.error("任务 [{}] cron 表达式非法 [{}]，调度暂停（修正后调用 refresh 复活）",
                        taskName, task.getCronExpression());
                return null;
            }
        };
        ScheduledFuture<?> future = taskScheduler.schedule(() -> executeTask(taskName), trigger);
        if (future != null) {
            futures.put(taskName, future);
        }
    }

    /** 执行模板：抢锁 → 落日志 → 执行 → 回写状态 → 释放锁 */
    void executeTask(String taskName) {
        String lockKey = "lock:task:" + taskName;
        String lockValue = instanceId + ":" + UUID.randomUUID();
        if (!lock.tryLock(lockKey, lockValue, 0, LOCK_LEASE_MS)) {
            // 多实例部署的正常现象：其他实例正在执行本任务
            log.info("任务 [{}] 被其他实例持锁，本次跳过", taskName);
            markSkipped(taskName);
            return;
        }
        TaskRunLog runLog = new TaskRunLog();
        runLog.setTaskName(taskName);
        runLog.setInstanceId(instanceId);
        runLog.setStartedAt(LocalDateTime.now());
        runLog.setSuccess(0);
        taskRunLogMapper.insert(runLog);

        boolean success = true;
        String message = "执行成功";
        try {
            Runnable task = taskRegistry.get(taskName);
            if (task == null) {
                throw new IllegalStateException("任务未注册到 TaskRegistry: " + taskName);
            }
            task.run();
        } catch (Exception e) {
            success = false;
            message = e.getMessage();
            log.error("任务 [{}] 执行失败", taskName, e);
        } finally {
            lock.unlock(lockKey, lockValue);
        }

        runLog.setFinishedAt(LocalDateTime.now());
        runLog.setSuccess(success ? 1 : 0);
        runLog.setMessage(message);
        taskRunLogMapper.updateById(runLog);

        scheduledTaskMapper.update(null, new LambdaUpdateWrapper<ScheduledTask>()
                .eq(ScheduledTask::getTaskName, taskName)
                .set(ScheduledTask::getLastRunAt, runLog.getStartedAt())
                .set(ScheduledTask::getLastRunResult, success ? "SUCCESS" : "FAILED")
                .set(ScheduledTask::getLastRunInstance, instanceId));
    }

    private void markSkipped(String taskName) {
        scheduledTaskMapper.update(null, new LambdaUpdateWrapper<ScheduledTask>()
                .eq(ScheduledTask::getTaskName, taskName)
                .set(ScheduledTask::getLastRunAt, LocalDateTime.now())
                .set(ScheduledTask::getLastRunResult, "SKIPPED_BY_LOCK")
                .set(ScheduledTask::getLastRunInstance, instanceId));
    }

    /** cron 变更/启停后调用：取消旧调度，按库中最新定义重排 */
    public void refresh(String taskName) {
        ScheduledTask task = findTask(taskName);
        cancel(taskName);
        if (task != null && task.getEnabled() != null && task.getEnabled() == 1) {
            schedule(taskName);
            log.info("任务 [{}] 已按新配置重排，cron=[{}]", taskName, task.getCronExpression());
        } else {
            log.info("任务 [{}] 已停用/删除，调度取消", taskName);
        }
    }

    /** 手动立即执行一次（同样走抢锁流程） */
    public void triggerNow(String taskName) {
        manualExecutor.submit(() -> executeTask(taskName));
    }

    /**
     * 故障转移演练：抢锁后挂住 60 秒不释放（模拟持锁实例崩溃）。
     * 租约 30 秒到期后其他实例（或本实例的下个周期）即可抢锁接管。
     * 仅测试环境使用。
     */
    public void simulateCrash(String taskName) {
        String lockKey = "lock:task:" + taskName;
        String lockValue = "crash-sim:" + UUID.randomUUID();
        manualExecutor.submit(() -> {
            if (!lock.tryLock(lockKey, lockValue, 0, LOCK_LEASE_MS)) {
                log.warn("simulateCrash：任务 [{}] 锁已被占用，无法模拟", taskName);
                return;
            }
            log.warn("simulateCrash：任务 [{}] 已持锁并挂起 60s（模拟崩溃，{}ms 后租约到期转移）",
                    taskName, LOCK_LEASE_MS);
            try {
                Thread.sleep(60_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            // 不主动释放：正常执行路径的 finally unlock 在「崩溃」场景下不会走到，
            // 这里解锁仅为避免单实例演示时锁被挂满 60s
            lock.unlock(lockKey, lockValue);
        });
    }

    /** 优雅停机：取消全部触发 → 停调度线程池 → 等手动任务排空 */
    @PreDestroy
    public void shutdown() {
        log.info("===== 调度器停机：取消 {} 个任务触发 =====", futures.size());
        futures.values().forEach(f -> f.cancel(false));
        futures.clear();
        taskScheduler.shutdown();
        manualExecutor.shutdown();
        try {
            manualExecutor.getThreadPoolExecutor().awaitTermination(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // 未主动释放的锁（如模拟崩溃线程）靠租约到期自然兜底
        log.info("===== 调度器停机完成 =====");
    }

    private void cancel(String taskName) {
        ScheduledFuture<?> future = futures.remove(taskName);
        if (future != null) {
            future.cancel(false);
        }
    }

    private ScheduledTask findTask(String taskName) {
        return scheduledTaskMapper.selectOne(
                new LambdaQueryWrapper<ScheduledTask>().eq(ScheduledTask::getTaskName, taskName));
    }

    /** 本实例标识：主机名@pid，执行日志与持锁者追踪用 */
    private static String resolveInstanceId() {
        try {
            return InetAddress.getLocalHost().getHostName() + "@" +
                    ManagementFactory.getRuntimeMXBean().getName().split("@")[0];
        } catch (Exception e) {
            return "unknown@" + ManagementFactory.getRuntimeMXBean().getName();
        }
    }

    public String getInstanceId() {
        return instanceId;
    }
}

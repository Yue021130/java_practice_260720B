# 分布式定时任务设计文档（第42章配套）

> 依据 `docs/第72篇：定时任务进阶——分布式锁 ＋ 动态Cron ＋ 故障转移.html` 落地。

## 一、架构

```
┌────────────┐  改 cron/启停    ┌──────────────┐
│  前端/REST  │ ───────────────→ │ scheduled_task│（元数据：cron/enabled）
└────────────┘                  └──────┬───────┘
                                       │ 每次触发重查
                              ┌────────▼─────────┐      抢锁成功
                              │ DynamicScheduler  │ ─────────────────→ 执行 Runnable
                              │ Trigger(cron 动态)│      抢锁失败 → SKIPPED_BY_LOCK
                              └────────┬─────────┘
                                       │ executeTask 模板
                     ┌─────────────────┼─────────────────────┐
                     ▼                 ▼                     ▼
              DistributedLock     task_run_log        scheduled_task
              (Redis SET NX EX)   (执行事实)          (last_run_* 回写)
```

## 二、三大主题设计

### 2.1 分布式锁（lock/）

**加锁**：`SET lock:task:{name} {instance@pid}:{uuid} NX EX 30`——一个命令完成「互斥 + 持有者记录 + 租约」。`tryLock` 支持有限自旋（waitMs=0 即非阻塞）。

**释放**（Lua，原子）：

```lua
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
else
    return 0
end
```

「先校验再删除」防的是经典事故：A 的锁因耗时而过期，B 抢到锁，A 执行完无脑 `DEL` 把 B 的锁删了，C 又进来——锁形同虚设。value 校验 + Lua 原子性缺一不可。

**接口化**：`DistributedLock` 抽接口，测试 mock、生产可换 Redisson（`RLock` 天然含看门狗）。

### 2.2 动态 Cron（schedule/DynamicScheduler）

不用 `@Scheduled(cron = "...")`，改用手动 `taskScheduler.schedule(runnable, trigger)`：

```java
Trigger trigger = ctx -> {
    ScheduledTask task = 重查 DB(taskName);       // ← 动态性的来源
    if (task == null || task.getEnabled() != 1) return null;  // 停用/删除：停止
    try {
        return new CronTrigger(task.getCronExpression()).nextExecutionTime(ctx);
    } catch (IllegalArgumentException e) {
        return null;                               // 非法表达式：停调，修复后 refresh 复活
    }
};
```

对比「cancel 旧 Future + reschedule」方案：**每次触发重查**无需维护 Future 生命周期，改 cron 只需落库（refresh 只是提前对齐，不改也能在下次触发时生效）；代价是每次触发多一次 DB 查询（任务级查询， negligible）。

### 2.3 故障转移

状态机视角：锁只有两种终局——「持有者主动释放」或「租约到期蒸发」。实例崩溃走第二条路：30s 后锁蒸发，任何实例下个触发周期 `SET NX` 成功即接管。执行日志的 `instance_id` 字段让转移过程可查（同一任务日志里出现两个 instanceId 即发生过转移）。

**`simulateCrash`** 用挂起线程模拟：抢到锁后 sleep 60s（远超 lease 30s）不释放，期间其他触发全部 SKIPPED_BY_LOCK，lease 到期后恢复——单实例也能完整观察转移窗口。

## 三、执行模板与幂等边界

锁保证「同一时刻不并发」，不保证「全局恰好一次」：崩溃恢复后任务可能被重跑一次。所以任务体自身要幂等（写库用业务唯一键/条件 update）。执行模板保证的是：可观测（日志）、可转移（租约）、不并发（锁）。

## 四、优雅停机

```
@PreDestroy:
  ① futures 全部 cancel(false)（不再触发新执行；false=不打断在跑的）
  ② taskScheduler.shutdown()（调度线程池优雅关闭）
  ③ manualExecutor.shutdown + awaitTermination(15s)（手动触发/run-now 排空）
  残留锁：租约到期兜底
```

呼应 39 章结论：@Scheduled/手动调度都要把「停触发 → 等线程 → 放锁」三步显式化，而不是依赖 JVM 强杀。

## 五、生产 Checklist

- [ ] 任务执行时间 << lease（30s），长任务拆段或换 Redisson 看门狗
- [ ] 任务体幂等（锁不保证 exactly-once）
- [ ] cron 修改接口加权限与审计（本工程已要求登录）
- [ ] task_run_log 定期归档（查询走索引 task_name）
- [ ] Redis 主从切换时锁可能短暂丢失（主从异步复制）——强一致场景用 RedLock（有争议）或 DB 锁兜底
- [ ] 多实例发布采用滚动更新，避免全部实例同时处于「停机排空」窗口
- [ ] 任务量到几十个/要控制台/要分片广播时，评估 xxl-job 替换

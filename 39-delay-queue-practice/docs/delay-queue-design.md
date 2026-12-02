# 延迟队列完整设计文档（第39章配套）

> 依据 `docs/第73篇：基于Redis的延迟队列实现——订单30分钟未支付自动取消.html` 整理，
> 含架构图、时序、停机/重启设计、代码索引与生产 Checklist。

## 一、需求与约束

- 下单后 30 分钟未支付，订单自动取消；
- 支付与取消可能并发（用户最后一刻支付）；
- 服务要发布、扩容、重启——过程中不能丢单、重复取消或把已支付订单取消掉；
-  Redis 可能故障。

## 二、方案选型（7 种延迟队列实现对比）

| 方案 | 精度 | 可靠性 | 复杂度 | 适用 |
| --- | --- | --- | --- | --- |
| JDK DelayQueue | 毫秒 | 进程内，重启丢 | 极低 | 单机内存任务 |
| DB 轮询 | 分钟级 | 高 | 低 | 量小、容忍分钟级延迟 |
| **Redis ZSET** | 秒级（可调） | 持久化 | 中 | **本章选型：中小规模生产** |
| Redis 键空间通知 | 秒级 | 不保证送达 | 低 | 不推荐（keyspace 通知可能丢） |
| RabbitMQ TTL+死信 | 秒级 | 高 | 高 | 已有 MQ 设施 |
| RocketMQ 延迟消息 | 固定等级 | 高 | 中 | RocketMQ 体系内 |
| 时间轮（HashedWheelTimer） | 毫秒 | 进程内 | 中 | 单机海量定时任务 |

选型理由：Redis 已在技术栈内；ZSET 支持任意延迟值（比 RocketMQ 固定等级灵活）；score 排序天然支持批量到期；ZCARD/ZRANGE 可直接做监控。

## 三、架构

```
┌────────────┐   下单(先落库)   ┌──────────┐   ZADD     ┌─────────────────┐
│  OrderController │ ───────────→ │ OrderService │ ───────→ │ Redis ZSET       │
└────────────┘                └──────────┘            │ delay:order      │
                                                      │ score=到期时间戳  │
┌────────────┐   @Scheduled 1s  ┌─────────────────┐   └────────▲─────────┘
│ 支付回调    │                  │ DelayQueueConsumer│          │ Lua 原子抢单
│ (状态机)    │                  │ consumerTick()    │ ─────────┘
└────────────┘                  └────────┬────────┘
                                         │ submit
                              ┌──────────▼────────┐
                              │ OrderCancelWorker  │  → OrderService.cancelIfPending
                              │ (线程池+traceId)   │    UPDATE ... WHERE status=PENDING_PAY
                              └───────────────────┘

兜底：CompensationScanner @Scheduled(cron 5min)
      SELECT 待支付且 expire_at<now → 条件 UPDATE 取消
```

## 四、关键设计点

### 4.1 Lua 原子抢单（RedisDelayQueue.GRAB_LUA）

```
ZRANGEBYSCORE key 0 now LIMIT 0 50   -- 查到期
for member in expired:
    if ZREM key member == 1:          -- 原子删除=抢单
        grabbed.add(member)
return grabbed
```

「查」和「删」必须是同一个原子操作：非原子实现下实例 A、B 同时查到订单 X，A 取消一次、B 又取消一次——B 甚至可能把 A 取消后用户重新下单的同名状态搅乱。Lua 让 Redis 单线程模型替我们做了互斥。

### 4.2 幂等与状态机（OrderService.cancelIfPending/pay）

所有流转都是条件 UPDATE：`WHERE id=? AND status='PENDING_PAY'`。三个竞态全部安全：

- 重复投递：第二次 UPDATE 影响行数 0，直接跳过；
- 支付与取消并发：只有一个能成功（行锁 + 条件判断）；
- 补偿扫描与队列消费并发：同上。

### 4.3 先落库再入队

create 顺序：INSERT 订单 → ZADD。若反了（先入队后落库），消费端可能查到不存在的订单。DB 是事实源，队列只是触发器。

### 4.4 兜底补偿（CompensationScanner）

Redis 故障、消息丢失、长期 pause——任何情况下订单都不允许永远待支付。每 5 分钟按 `expire_at` 索引扫描，条件 UPDATE 取消。代价是最坏多等 5 分钟；所以它是兜底线，正常路径靠 ZSET 秒级取消。

## 五、优雅停机与重启（本章招牌）

### 5.1 为什么定时任务是核心

@Scheduled 任务由 Spring 的 ScheduledTaskRegistrar 管理，属于容器生命周期的一部分。`server.shutdown=graceful` 停机时，容器按 SmartLifecycle 阶段倒序关闭——调度器在 Web 容器之后、连接池之前停止触发。这意味着：**停机瞬间在跑的 tick 跑完后，不会再有新的 tick**，不需要自己写线程中断逻辑。裸线程循环则必须自己处理 interrupt、join、超时，容易写成「进程退不出」。

### 5.2 停机时序

```
SIGTERM
 ├─ Web 容器停止接收新 HTTP 请求（K8s 中配合 preStop sleep 5s 等 Endpoint 摘除）
 ├─ @Scheduled 调度停止（无新 tick）
 ├─ @PreDestroy GracefulShutdownManager：
 │    ├─ consumer.pause()          # 双保险：阻断在途 tick
 │    └─ worker.shutdownAndAwait() # 等已提交取消任务完成（30s）
 ├─ 数据源/Redis 连接关闭
 └─ 进程退出
```

配置：`server.shutdown=graceful`、`spring.lifecycle.timeout-per-shutdown-phase=20s`、线程池 `waitForTasksToCompleteOnShutdown=true` + `awaitTerminationSeconds=30`。

K8s：`terminationGracePeriodSeconds ≥ 35`（20s 阶段预算 + 线程池 30s 取大 + 余量）；`preStop: exec: sleep 5`。

### 5.3 重启恢复

- 未消费消息：ZSET 持久化在 Redis，重启后 consumerTick 继续；
- 在途任务：已提交的取消任务要么在停机前排空，要么进程被杀后由补偿扫描/重启后的队列兜底（消息还在 ZSET 就说明没被 ZREM，重启后重新抢到）；
- 重复执行：状态机幂等，重放无副作用。

## 六、观测

- `GET /api/queue/stats`：ZCARD（堆积量告警阈值）、submitted/completed（消费速率）、running；
- 日志：produce/抢到/取消都带 traceId（TaskDecorator 透传）；
- Redis：`ZCARD delay:order`、`ZRANGEBYSCORE delay:order 0 <now>` 直接排查。

## 七、生产 Checklist

- [ ] Redis 开持久化（RDB+AOF），ZSET 不丢
- [ ] Lua 脚本与状态机条件 UPDATE 禁止绕过（代码评审红线）
- [ ] 消费线程池队列有界 + CallerRuns/降级策略
- [ ] 补偿扫描周期按业务容忍度设定（30min 单 → 5min 合适）
- [ ] stats 的 pending 接告警（堆积暴涨 = 消费异常）
- [ ] pause 接口加权限与审计（运维操作留痕）
- [ ] 多实例部署验证（Lua 抢单无重复取消，日志可见「无需处理（幂等跳过）」）
- [ ] 发布走滚动更新 + preStop，验证「未完成任务数 0」日志

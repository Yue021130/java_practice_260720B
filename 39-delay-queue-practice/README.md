# 第39章：生产级延迟队列实战（Redis ZSET + 定时任务消费 + 优雅停机/重启）

## 一、业务背景

「下单 30 分钟未支付自动取消」是电商标配。实现它的本质是**延迟消息**：消息不在投递时消费，而在指定时间之后才可消费。本章依据 `docs/` 原文档，用 **Redis ZSET 延迟队列**落地完整生产方案，并按需求把**定时任务（@Scheduled）作为消费与优雅停机的核心机制**：

- 生产：下单时 `ZADD delay:order <到期时间戳> <orderId>`；
- 消费：**@Scheduled 每 1 秒** Lua 原子抢单（`ZRANGEBYSCORE + ZREM`，多实例防重复消费），提交线程池异步取消订单；
- 兜底：另一个 **@Scheduled cron** 每 5 分钟扫 DB，超时未支付强制取消（Redis 故障也不丢单）；
- **优雅停机**：`server.shutdown=graceful` + 定时任务生命周期管理 + 在途任务排空 + ZSET 持久化续消费；
- 幂等：状态机条件 UPDATE，重复投递/并发消费/支付取消竞态全部安全。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + Spring Data Redis（Lettuce） |
| 延迟队列 | Redis ZSET + Lua 原子抢单脚本 |
| 调度 | @Scheduled（fixedDelay 消费 / cron 补偿）+ ThreadPoolTaskExecutor |
| 停机 | graceful shutdown + @PreDestroy 排空 + timeout-per-shutdown-phase |
| ORM | MyBatis-Plus 3.5.5 + MySQL 8.0 |
| 文档 | springdoc-openapi 1.7（/swagger-ui.html + /v3/api-docs） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 前端 | Vue3 + Vite 5 + Element Plus + Pinia + Axios |

## 三、项目结构

```
39-delay-queue-practice/
├── pom.xml
├── docs/
│   ├── 第73篇：基于Redis的延迟队列实现——订单30分钟未支付自动取消.html
│   └── sql/schema.sql
├── src/main/java/com/example/dqp/
│   ├── DqpApplication.java                # @EnableScheduling
│   ├── delay/                             # 【本章核心】
│   │   ├── RedisDelayQueue.java           # ZADD 生产 + Lua 抢单 + ZCARD
│   │   ├── DelayQueueConsumer.java        # @Scheduled(fixedDelay=1s) 消费 tick
│   │   ├── OrderCancelWorker.java         # 取消线程池（优雅关闭+traceId 透传）
│   │   ├── CompensationScanner.java       # @Scheduled(cron) DB 兜底扫描
│   │   ├── GracefulShutdownManager.java   # @PreDestroy 停机编排
│   │   ├── OrderStatus.java               # 状态机三态
│   │   ├── DelayMessage.java / TraceContext.java / MdcTaskDecorator.java
│   ├── controller/OrderController.java    # 创建(含延迟配置)/支付/分页/详情
│   ├── controller/QueueController.java    # stats/pause/resume 监控运维
│   ├── service/OrderService.java          # create/pay/cancelIfPending(条件update)
│   └── ...
├── src/main/resources/application.yml     # server.shutdown=graceful 等
└── web/                                   # 订单页 + 队列监控页 + 停机演练卡片
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/order | 创建订单 {orderNo, amount, delaySeconds}，入延迟队列 |
| POST | /api/order/{id}/pay | 模拟支付（状态机流转，已取消/已支付会 400） |
| GET | /api/order/page | 分页（看状态自动从 PENDING_PAY → CANCELLED） |
| GET | /api/order/{id} | 详情 |
| GET | /api/queue/stats | {pending, submitted, completed, running} |
| POST | /api/queue/pause / resume | 暂停/恢复消费 |

## 五、运行方式

```bash
# 前置：MySQL 8.0 + Redis（docker run -d -p 6379:6379 redis:7）
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

验证延迟取消：创建订单延迟选「30 秒」→ 列表观察状态自动变「已取消」；`redis-cli ZRANGE delay:order 0 -1 WITHSCORES` 看队列内容。

## 六、核心场景说明

### 6.1 下单到时序

```
POST /api/order
  → OrderService.create：先落库（PENDING_PAY, expireAt）【DB 是事实源】
  → RedisDelayQueue.produce：ZADD delay:order <now+30s> <orderId>

到期（@Scheduled 每秒）：
  → Lua：ZRANGEBYSCORE 查到期 → 逐个 ZREM，删成功的才返回
  → OrderCancelWorker.submit → OrderService.cancelIfPending
  → UPDATE ... SET status=CANCELLED WHERE id=? AND status='PENDING_PAY'（幂等）
```

### 6.2 优雅停机链路（按需求以定时任务为核心）

```
docker stop -t 30 <container>（或 Ctrl+C）
  → SIGTERM，Boot graceful：Web 容器停止接收新请求
  → Spring 生命周期停止 @Scheduled 调度（consumerTick/补偿扫描不再触发）
  → GracefulShutdownManager.@PreDestroy：
      ① consumer.pause()（双保险，阻断在途 tick）
      ② worker.shutdownAndAwait()：等已提交的取消任务全部完成（30s 上限）
  → 关闭 Redis/MySQL 连接，进程退出
```

验证点：暂停在途取消时停机，日志应出现「等待在途任务完成 → 已停机，未完成任务数 0」。

### 6.3 重启恢复

- ZSET 持久化在 Redis：停机期间到期的消息不丢，重启后 consumerTick 继续抢单消费；
- 万一 Redis 数据丢失：`CompensationScanner` 按 `expire_at` 索引扫 DB 强制取消；
- 消费幂等：重复投递同一 orderId，条件 UPDATE 只成功一次。

## 七、八股速记

1. **延迟队列 7 种实现对比**：JDK DelayQueue（单机内存，重启丢）/ DB 轮询（简单但全表扫描压力大）/ **Redis ZSET（本章：秒级精度、持久化、可监控）** / Redis 键空间通知（不保证送达）/ RabbitMQ TTL+死信（正规军但架构重）/ RocketMQ 延迟消息（固定等级，灵活度差）/ 时间轮（单机高性能）。
2. **ZSET 原理**：member=消息 id，score=到期时间戳；消费按 score 范围查询；**Lua 原子抢单**防多实例重复消费（查出+删除必须原子）。
3. **幂等**：状态机条件 UPDATE；先落库再入队（DB 是事实源）。
4. **兜底**：DB 定期扫描补偿，最终一致性。
5. **定时任务与优雅停机**：@Scheduled 受 Spring 生命周期管理，graceful 停机自动停止触发；比裸线程循环省去线程中断的自管理；pause/resume 一个标志位。
6. **停机编排**：Web 停收新请求 → 调度停止 → 在途任务排空（awaitTermination）→ 关连接；K8s 配 preStop sleep + terminationGracePeriod。
7. **精度权衡**：扫描间隔 1s = 延迟误差 ≤1s + Lua 批大小限制吞吐；更高精度用更短间隔或 Streams 方案。
8. **多实例**：Lua 抢单天然互斥，水平扩消费者只加吞吐不冲突。

详见 **docs/delay-queue-design.md**。

## 八、测试验证

```bash
mvn clean test   # 14 例：Lua 脚本 3 + 消费者 4 + 取消执行器 2 + 补偿扫描 3 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

# WebSocket 进度推送设计文档（第41章配套）

> 依据 `docs/第76篇：批量任务进度条设计——WebSocket实时推送进度.html` 落地，
> 与 37 章轮询版形成对照。

## 一、架构

```
浏览器                        Spring Boot                        线程池
  │  POST /api/batch/submit      │                                  │
  │ ───────────────────────────→ │                                  │
  │                              │ BatchTaskEngine.submit           │
  │                              │ ───────────────────────────────→ │
  │                              │   runBatch: 三阶段执行            │
  │                              │   publishEvent(ProgressEvent) ←──│
  │                              │      │                           │
  │                              │ ProgressEventListener(@Async)    │
  │                              │   ├─ pushService.updateSnapshot  │
  │                              │   ├─ pushService.broadcast       │
  │                              │   └─ DONE → syncStatsToDb        │
  │  GET /{id}/snapshot          │                                  │
  │ ───────────────────────────→ │ ProgressPushService.getSnapshot  │
  │ ←── 快照（断线补偿）          │                                  │
  │                              │                                  │
  │  WS /ws?token=xxx            │                                  │
  │  STOMP SUBSCRIBE /topic/progress/{batchId}                     │
  │ ←──────── convertAndSend 实时事件 ──────────────────────────   │
```

## 二、时序：一次批量任务

1. 前端提交 → 引擎创建快照（VALIDATING）并入队执行；
2. 校验阶段发 STAGE 事件 → 推送；
3. 逐条处理：每条发 ITEM/ERROR 事件 → 推送（生产可按 5% 步进降频）；
4. 完成发 DONE → 推送 + 统计落库（最终一致）；
5. 前端任何时刻进入：先拉快照（REST）→ 再订阅（WS），两者字段同源。

## 三、关键设计决策

### 3.1 事件解耦（引擎不碰 WS 不碰 DB）

引擎只 `publishEvent`；监听线程做快照/推送/落库。收益：任务执行线程零阻塞（@Async 独立线程池）；落库失败不拖垮执行；DB 同步逻辑可独立演进。代价：最终一致（DONE 落库晚于 DONE 事件），可接受。

### 3.2 快照与事件同源

`ProgressSnapshot` 同时是 REST 响应和 WS 事件的字段来源，由事件驱动维护在 `ProgressPushService.snapshotMap`。前端「快照 + 增量」模型因此**不会乱序**——快照就是事件流截止当前的状态。

### 3.3 握手鉴权流程

```
客户端: new SockJS('/ws?token=' + token)
服务端: WsAuthHandshakeInterceptor.beforeHandshake
        ├─ token 缺失 → 401 拒绝升级
        ├─ TokenValidator.valid(token) == false → 401 拒绝
        └─ 通过 → attributes 记录用户，升级连接
STOMP : CONNECT → SUBSCRIBE /topic/progress/{batchId} → 开始收事件
```

`TokenValidator` 是接口：生产用 Sa-Token 实现（`getLoginIdByToken`），测试 mock。静态门面（StpUtil）直接写进拦截器会让这类测试只能走集成测试——接口化的直接动机。

### 3.4 优雅停机（呼应 39 章）

```
SIGTERM → graceful 停收 HTTP 新请求
       → @PreDestroy ProgressShutdownManager：
           ① convertAndSend(/topic/progress/broadcast, SERVER_STOPPING)
           ② engine.shutdownAndAwait()（在途批次排空，30s 上限）
```

前端收到 SERVER_STOPPING → 提示「服务器停机中」→ SockJS 断线后按退避自动重连（页面保活时）。

### 3.5 集群化演进路线

| 阶段 | 方案 | 代价 |
| --- | --- | --- |
| 单机（本章） | 内存 SimpMessagingTemplate | 实例间不互通 |
| 多实例 | Redis pub/sub：监听侧 publish，各实例 subscribe 后本地 convertAndSend | 顺序性弱（pub/sub 不保序） |
| 高可靠 | 外部 STOMP Broker（RabbitMQ relay / ActiveMQ） | 运维成本 |

## 四、生产 Checklist

- [ ] wss（TLS）+ token 短时效化，降低查询参数泄露风险
- [ ] 事件按 5% 步进降频（避免高频小批次打满推送带宽）
- [ ] 快照 Map 加 TTL/上限（防内存膨胀）
- [ ] WS 端点纳入限流与连接数监控（SockJS 会话数指标）
- [ ] 停机广播后前端禁止「立即重连风暴」（退避 + 随机抖动）
- [ ] 多实例前先上 Redis pub/sub，并验证进度事件乱序对前端的影响（快照兜底后影响有限）

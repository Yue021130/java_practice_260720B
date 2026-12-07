# 第41章：批量任务进度 WebSocket 实时推送实战

## 一、业务背景

批量任务（导入/同步）执行几十秒到几分钟，用户盯着转圈不如看进度长出来。37 章用**轮询**实现了进度条，本章按 `docs/` 原文档升级为**WebSocket 推送版**：进度事件产生即送达，附带轮询版没有的一整套工程问题——**握手鉴权、订阅模型、断线快照补偿、优雅停机广播**。

业务载体：批量任务引擎（校验 → 逐条处理 → 完成三阶段），前端实时进度条 + 滚动日志；批次记录落 `batch_task` 表，进度走 STOMP 广播。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + spring-boot-starter-websocket（STOMP + SockJS） |
| 实时推送 | SimpMessagingTemplate 广播 `/topic/progress/{batchId}` |
| 解耦 | ApplicationEvent + @Async（引擎发事件，监听侧推送/落库，34 章同款） |
| 鉴权 | Sa-Token JWT；握手拦截器校验 `?token=`（TokenValidator 接口可测） |
| ORM | MyBatis-Plus 3.5.5 + MySQL 8.0（batch_task） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus + SockJS 1.6 + @stomp/stompjs 7 |

## 三、项目结构

```
41-websocket-progress-practice/
├── pom.xml
├── docs/（原文档 + websocket-progress-design.md + sql/schema.sql）
├── src/main/java/com/example/bwp/
│   ├── BwpApplication.java            # @EnableAsync
│   ├── progress/                      # 【本章核心】
│   │   ├── BatchTaskEngine.java       # 提交批次 → 线程池执行 → 发 ProgressEvent
│   │   ├── ProgressSnapshot.java      # 快照模型（REST 与 WS 共用）
│   │   ├── ProgressEvent.java         # 事件模型（STAGE/ITEM/ERROR/DONE/SERVER_STOPPING）
│   │   ├── ProgressEventListener.java # @Async：更新快照 + 广播 + DONE 落库
│   │   ├── ProgressPushService.java   # 快照缓存 + convertAndSend
│   │   ├── ProgressShutdownManager.java # @PreDestroy：停机广播 + 引擎排空
│   │   └── BatchStage.java
│   ├── config/
│   │   ├── WebSocketConfig.java       # STOMP 端点 /ws + SockJS + /topic 代理
│   │   ├── WsAuthHandshakeInterceptor.java # 握手鉴权（唯一鉴权时机）
│   │   └── AsyncConfig.java           # 事件消费线程池
│   ├── security/TokenValidator.java   # 令牌校验接口（Sa-Token 实现，可 mock）
│   └── service|controller（BatchTaskService/BatchController/Auth）
└── web/                               # 实时进度页（STOMP 客户端）+ 批次历史页
```

## 四、接口清单

> 业务接口需 `Authorization: <token>`（admin/123456）；WS 连接 `/ws?token=<token>`。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/batch/submit | 提交批次 {batchType,total,perItemMs,failRatePermille} → batchId |
| GET | /api/batch/{batchId}/snapshot | 进度快照（断线补偿用） |
| GET | /api/batch/page、/{id} | 批次历史 |
| WS | /ws（SockJS） | STOMP 订阅 `/topic/progress/{batchId}` 收实时事件 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

验证：实时进度页提交 100 条（单条 100ms）→ 进度条平滑推进、日志区滚动出 ITEM/ERROR 行；期间刷新页面，快照先恢复进度再续上增量。

## 六、核心场景说明

### 6.1 推送链路

```
POST /submit → BatchTaskEngine.submit
  → 线程池执行（VALIDATING → 逐条处理 → DONE）
  → publishEvent(ProgressEvent)
  → ProgressEventListener（@Async）：updateSnapshot + convertAndSend(/topic/progress/{id})
  → 前端 STOMP 订阅收到事件 → 进度条/日志更新
  → DONE 事件额外触发 syncStatsToDb（最终统计落 batch_task）
```

### 6.2 断线补偿（快照 + 增量 = 最终一致）

前端进入页面：**先 REST 拉快照**（含当前 stage/processed/percent）→ **再订阅 WS 收增量**。断线重连后重复这个顺序——即使漏掉若干事件，快照永远反映事件流最新状态，不会出现进度倒退或跳变。这是推送式进度对轮询式的最大工程差异：轮询天然一致，推送需要补偿设计。

### 6.3 握手鉴权（八股实证）

浏览器 WS API 不能带自定义头，token 走 `?token=` 查询参数；`WsAuthHandshakeInterceptor.beforeHandshake` 调 `TokenValidator` 校验，非法直接 401 拒绝升级。**WS 必须在握手时鉴权**——连接一旦建立服务端就能主动推消息，消息层再鉴权已经晚了。`TokenValidator` 抽成接口是因为 Sa-Token 的 StpUtil 是静态门面无法 mock（`WsAuthHandshakeInterceptorTest` 直接 mock 接口）。

### 6.4 优雅停机呼应 39 章

`@PreDestroy`：广播 `SERVER_STOPPING` 到 `/topic/progress/broadcast`（前端提示重连）→ 引擎 `shutdownAndAwait()` 排空在途批次。

## 七、八股速记

1. **WS vs 轮询 vs SSE**：轮询（实现简单、时延=间隔、无用请求多）；SSE（单向推送、HTTP 友好、断线自动重连、仅文本）；**WS（双向、开销最小、需处理鉴权/代理）**——进度推送是单向场景，SSE 也够，选 WS 是为了统一后续双向需求（如任务控制）。
2. **STOMP vs 原生 WS**：STOMP 在 WS 之上加了订阅/目的地语义（SUBSCRIBE /topic/x），不用自己设计路由协议；Spring 的 `convertAndSend` 自动序列化。
3. **握手鉴权**：唯一时机；浏览器带 token 用查询参数（配合 wss）；校验失败拒绝升级。
4. **订阅模型**：topic 按 batchId 隔离，多批次互不串扰；公共事件走 broadcast 主题。
5. **断线补偿**：快照 + 增量；快照与事件同源（都由事件驱动）保证不乱序。
6. **集群边界**：SimpMessagingTemplate 广播只覆盖本实例连接；多实例需 Redis pub/sub 或外部 Broker（RabbitMQ Relay）转发。
7. **容量**：SockJS 每连接成本、心跳、网关连接数上限；单实例万级连接需调优 Tomcat/NIO。
8. **优雅停机**：广播停机事件 + 在途任务排空，客户端收到 SERVER_STOPPING 进入重连等待。

详见 **docs/websocket-progress-design.md**。

## 八、测试验证

```bash
mvn clean test   # 13 例：快照 3 + 引擎事件序列/确定性失败 2 + 推送快照/广播主题 3 + 握手鉴权 3 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

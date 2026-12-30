# 第53章：异步任务编排实战（串行/并行/超时/异常回滚——下单发券积分通知完整案例）

## 一、业务背景

下单后要同时干三件事：发券、加积分、发通知。写死的顺序调用有三问题：慢（串行耗时累加）、脆（通知失败连累订单）、乱（补偿逻辑散落）。本章依据 `docs/` 原文档落地一个轻量编排引擎：CompletableFuture.allOf 并行、关键/非关键任务分级、Saga 逆序补偿、超时控制。

> 与 02/24 章关系：02 章是 CompletableFuture 基础知识点之一、24 章是 @Async 基础——本章是编排引擎专项，不复读基础。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + CompletableFuture 编排 |
| 补偿 | Saga 逆序补偿注册表（关键任务失败触发） |
| 存储 | MyBatis-Plus + MySQL 8.0（biz_order / orchestration_record） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
53-async-orchestration-practice/
├── pom.xml
├── docs/（原文档 + orchestration-design.md + sql/schema.sql）
├── src/main/java/com/example/ao/
│   ├── AoApplication.java
│   ├── orchestration/                  # 【本章核心】
│   │   ├── Orchestrator.java           # allOf 并行 + orTimeout + 补偿引擎
│   │   ├── TaskSpec.java               # 任务定义（名称/关键性/超时/注入失败）
│   │   ├── TaskResult.java             # 单任务结果
│   │   └── CompensationRegistry.java   # 补偿注册表（幂等可重放）
│   ├── service/OrderOrchestrationService.java  # 下单编排业务层
│   └── controller/OrchestratorController.java
└── web/                               # 编排实验室：三开关注入失败/延迟 → 时间线
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/order/create | 下单编排（failCoupon/failPoints/slowNotifyMs 演示开关） |
| GET | /api/order/page | 订单分页（状态观察） |
| GET | /api/order/{id} | 详情 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验：① 正常下单 → CONFIRMED；② 勾「发券失败」→ ROLLED_BACK + 补偿记录；③ 勾「通知延迟 2s」→ 通知 TIMEOUT 但订单仍 CONFIRMED（非关键不回滚）；④ 两坑组合看逆序补偿。

## 六、核心场景说明

### 6.1 四个编排关键词的落点

```
并行：CompletableFuture.allOf（三任务同开）
分级：critical（失败回滚）/ nonCritical（失败告警不回滚）
超时：orTimeout(500ms)——超时不取消任务（任务可能还在跑），
      只让等待方提前失败；真实取消要任务体响应中断
补偿：Saga 逆序——后发成功的先撤，补偿动作必须幂等可重放
```

### 6.2 回滚的幂等性

补偿动作（撤券/撤积分/撤订单）必须幂等可重放：超时场景下补偿可能在任务真正完成前发出，任务随后完成又产生了状态——**补偿的可重放性是最后的防线**。本演示里补偿只打日志（生产接真实回滚接口），幂等约束写在注释与八股里。

## 七、八股速记

1. **CompletableFuture 操作符**：thenCompose（串行依赖）/ allOf（并行聚合）/ orTimeout（超时提前失败）/ exceptionally（异常转结果）。
2. **关键性分级原则**：影响订单成立的（券/积分/支付）critical；外围通知/上报 nonCritical。
3. **Saga vs 本地消息表**：编排适合短链路（几步内）、同步语义场景；跨服务长事务上 MQ 事务消息/工作流引擎。
4. **超时 vs 取消**：orTimeout 只让 future 失败，任务体还在跑；要真取消，任务体必须检查中断标志。
5. **编排 vs 工作流引擎**：步骤 ≤5 且固定→手写编排；步骤多/需审批流/要可视化→Temporal/Netflix Conductor。
6. **线程池隔离**：编排线程池与业务线程池分开，防监听器堆积拖垮主流程。
7. **补偿幂等**：补偿动作必须可重放（撤两次=撤一次），否则超时重试后状态错乱。
8. **观测**：编排记录（各任务耗时/失败原因/补偿日志）落库——排障与回放的事实验。

详见 **docs/orchestration-design.md**。

## 八、测试验证

```bash
mvn clean test   # 7 例：全成功/关键失败补偿/非关键不回滚/超时/补偿逆序/密码
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

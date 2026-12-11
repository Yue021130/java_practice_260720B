# 第44章：Spring 事件异步化与事务边界实战（监听器异常导致回滚的坑）

## 一、业务背景

事件机制用久了总会踩到这两个坑：**同步监听器在发布方事务里抛异常，主事务被静默回滚**（订单插进去又消失了）；**异步监听器抛异常，调用方毫无感知**，异常无声消失。本章依据 `docs/` 原文档（@Async + 自定义事件 + 事务边界），把「监听器类型 × 异常」做成 **6 组合行为矩阵**——同一个订单创建事务发布同一事件，每种组合一个监听器，前端逐个点按，直接观察订单是否落库、异常归谁。

> 34 章已讲事务事件基础（AFTER_COMMIT 防「通知早于提交」），本章不复读，聚焦**异常处理矩阵**与**异步化工程细节**。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + 事件机制（@EventListener / @TransactionalEventListener / @Async） |
| 异步治理 | 事件专用线程池 + AsyncUncaughtExceptionHandler（异常兜底出口） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（biz_order / event_record） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
44-event-transaction-practice/
├── pom.xml
├── docs/（原文档 + event-transaction-matrix.md + sql/schema.sql）
├── src/main/java/com/example/evt/
│   ├── EvtApplication.java            # @EnableAsync（缺了它 @Async 静默退回同步）
│   ├── event/OrderCreatedEvent.java   # 带 mode 字段（condition 路由 6 监听器）
│   ├── event/MatrixModes.java         # 6 组合常量
│   ├── listener/MatrixListeners.java  # 【核心】6 个监听器：先落记录再按剧本抛异常
│   ├── config/AsyncConfig.java        # 事件线程池 + AsyncUncaughtExceptionHandler
│   ├── service/EventLabService.java   # 有事务/无事务两条发布路径 + 结果判定
│   └── controller/EventLabController.java
└── web/                               # 6 格矩阵卡片页：点按即见行为证据
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/lab/trigger/{mode} | 触发组合；返回 HTTP 结果 + 订单是否落库 + 消费记录条数 + 解读 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

矩阵页逐个点按 6 个组合，对照「订单落库 / 消费记录」两个 tag 与下方结论卡。

## 六、核心场景：6 组合行为矩阵

| 组合 | 监听器注解 | 异常行为 | 订单 | 消费记录 |
| --- | --- | --- | --- | --- |
| SYNC_THROW | `@EventListener`（无事务路径） | 传播给发布方 → HTTP 500 | 已落库（自动提交） | 已落库 |
| **TX_SYNC_THROW（主角坑）** | `@EventListener`（事务内） | 标记 rollback-only → **主事务回滚** | **被回滚** | **随事务消失** |
| **BEFORE_COMMIT_THROW（第二坑）** | `@TransactionalEventListener(BEFORE_COMMIT)` | 提交前校验失败 → **回滚** | **被回滚** | **随事务消失** |
| AFTER_COMMIT | `@TransactionalEventListener(AFTER_COMMIT)` | 不影响已提交事务 | 已落库 | 已落库 |
| ASYNC | `@Async + @EventListener` | 调用方立即返回；异常被 **AsyncUncaughtExceptionHandler** 吞掉 | 已落库 | 异步延迟落库 |
| ASYNC_AFTER_COMMIT | `@Async + AFTER_COMMIT` | 提交后异步，异常进 Handler | 已落库 | 异步延迟落库 |

**最有说服力的证据**：两个「坑」组合下，连监听器自己插入的消费记录都查不到——记录与订单在同一个事务里，监听器抛异常把它们一起带走了。「查无此记录」就是坑发生的直接物证。

## 七、八股速记

1. **主角坑**：`@EventListener` 默认同步执行，运行在**发布方事务内**——它抛的异常就是事务内异常，回滚理所当然；防法：监听器内 try-catch 非关键异常，或换 AFTER_COMMIT/异步。
2. **BEFORE_COMMIT 同样回滚**：它仍在事务提交前，异常照样让事务滚掉——只有 AFTER_COMMIT/AFTER_ROLLBACK/AFTER_COMPLETION 是「安全区」。
3. **异步异常吞噬**：void 的 @Async 方法异常无法返回给调用方（调用早返回了），唯一出口是 `AsyncUncaughtExceptionHandler`——不配 = 无声消失。
4. **fallbackExecution**：`@TransactionalEventListener` 在非事务环境默认不触发（fallbackExecution=false），发布方忘加 @Transactional 事件会静默丢失。
5. **@Async 自调用失效**：this 调用不走代理（34 章同款）。
6. **线程池隔离**：事件消费用独立线程池，防监听器堆积拖垮业务线程（CallerRunsPolicy 兜底不丢事件）。
7. **选型决策表**：通知类动作 → AFTER_COMMIT + @Async（双保险）；提交前校验 → BEFORE_COMMIT（接受回滚语义）；同步审计 → 监听器内吞异常。
8. **可观测**：异步链路必须留痕（消费记录/日志），否则「吞异常」无从排查。

详见 **docs/event-transaction-matrix.md**。

## 八、测试验证

```bash
mvn clean test   # 10 例：矩阵常量 2 + 监听器剧本 4（先记录再抛/安全组合）+ 服务发布与判定 2 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

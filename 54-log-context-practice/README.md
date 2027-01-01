# 第54章：统一日志上下文实战（自动注入用户ID/IP/请求路径，每行日志自带身份标签）

## 一、业务背景

排查问题时翻日志，只看到「下单成功」不知道是谁下的、从哪来、哪个请求——三问不知。本章依据 `docs/` 原文档，用 **MDC 多字段统一注入**解决：每行日志自带 `traceId / userId / clientIp / requestPath / method` 身份标签，检索时可按任一字段切分。

> 与 37/50 章关系：37 章只有 traceId 单字段、50 章讲 JSON 化；本章是身份标签组合——MDC 多字段 + 注入时机坑（Filter 必须在认证之后才有 userId）。不复读 37 章基础。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + SLF4J MDC |
| 核心 | LogContextFilter（@Order 在 Sa-Token 认证之后，userId 才能拿到） |
| 存储 | MyBatis-Plus + MySQL 8.0（biz_order） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
54-log-context-practice/
├── pom.xml
├── docs/（原文档 + log-context-design.md + sql/schema.sql）
├── src/main/java/com/example/lcx/
│   ├── LcxApplication.java
│   ├── context/LogContextFilter.java   # 【核心】MDC 五字段注入 + finally 全清
│   ├── demo/OrderService.java          # 演示业务（日志带身份标签）
│   └── controller/LogContextController.java
├── src/main/resources/logback-spring.xml   # pattern 带全部五个 MDC 字段
└── web/                               # 操作页 + 原理卡
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/demo/order | 下单（登录态：日志带 userId/IP/路径） |
| GET | /api/demo/order/{id} | 查询（同上） |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验：登录后点「下单」→ 后端控制台日志行含 `[traceId] [admin] [IP] [/api/demo/order] [POST]`；退出登录再操作 → 同一行日志的 `[admin]` 变 `[anonymous]`——注入时机与登录态的差异现场。

## 六、核心场景说明

### 6.1 注入时机坑（本章关键）

Filter 必须在 Sa-Token 认证 Filter **之后**注册——顺序错了 `StpUtil` 拿不到登录态，`userId` 永远 `anonymous`。本章用 `@Order(Ordered.LOWEST_PRECEDENCE)` 保证在认证之后执行，代码注释标清。

### 6.2 字段规范与 pattern

```
时间 | 级别 | [线程] | [traceId] | [userId] | [clientIp] | [requestPath] | [method] | logger - 消息
```

五个身份字段在 pattern 里都是 `%X{key}` 格式，缺失输出 `-` 不炸——与结构化 JSON 日志（50 章）的字段名一一对应。

## 七、八股速记

1. **MDC 是 ThreadLocal 日志上下文**：37 章已讲不重复；本章演示「多字段组合」。
2. **注入时机坑**：认证后才有 userId，Filter 顺序决定 MDC 内容——最常见的「日志里 userId 永远是 anonymous」根因。
3. **字段规范**：traceId 链路 / userId 身份 / clientIp 来源 / requestPath+method 定位——五个就够覆盖「谁/从哪/做什么」。
4. **X-Forwarded-For 信任边界**：可被伪造，取第一个做展示；安全判定要配合网关鉴权。
5. **检索价值**：按 userId 拉全部操作日志、按 IP 追踪异常来源、按路径聚合接口耗时——身份标签让日志从「文本流水」变「可检索数据」。
6. **敏感字段永不进日志**：密码、token、身份证——日志里只有身份标签，没有敏感内容。
7. **与 JSON 结构化组合**：同一套 MDC 字段既是文本列又是 JSON 字段，双形态共用。
8. **MDC 清理铁律**：finally 全清，否则线程复用串号（37 章同款）。

详见 **docs/log-context-design.md**。

## 八、测试验证

```bash
mvn clean test   # 7 例：Filter 4（全字段写入+清理/traceId 透传/IP 提取/生成）+ pattern 锁定 1 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

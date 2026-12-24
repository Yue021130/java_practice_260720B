# 第50章：结构化 JSON 日志实战（ELK 友好，让日志从"文本"变"数据"）

## 一、业务背景

文本日志靠 grep 检索：想查「金额大于 500 的支付失败日志」得写正则、怕空格、难聚合。结构化 JSON 日志让每个字段独立可查——本章依据 `docs/` 原文档，用 **LoggingEventCompositeJsonEncoder 字段级配方**（比 38 章的 LogstashEncoder 更进一层）落地 JSON 日志 + **模拟 ELK 按字段检索**前端，体验日志变数据。

> 与 38 章关系：38 章在加固框架里用 LogstashEncoder 开 JSON 输出（一节带过）；本章是专项——字段级配方、StructuredArguments、多行栈处理、检索体验。

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + logstash-logback-encoder 7.2（适配 logback 1.2） |
| 配方 | LoggingEventCompositeJsonEncoder：timestamp/level/logger/thread/message/MDC/arguments/stack_trace |
| 检索 | 读 logs/app.json 文件按字段过滤（模拟 ES 查询语义） |
| 存储 | MySQL 8.0（sys_user） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
50-json-logging-practice/
├── pom.xml
├── docs/（原文档 + json-logging-design.md + sql/schema.sql）
├── src/main/java/com/example/jsl/
│   ├── JslApplication.java
│   ├── logging/                       # 【本章核心】
│   │   ├── LogDemoService.java        # 四类演示日志（普通/MDC/业务字段/异常栈）
│   │   └── LogQueryService.java       # 按字段检索（模拟 ELK）
│   └── controller/LogLabController.java
├── src/main/resources/logback-spring.xml   # 双配方：默认文本 / structured=Composite JSON
└── web/                               # 日志实验室：产生→检索→文本vsJSON对照
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/log/demo/plain\|mdc\|fields\|exception | 产生四类演示日志 |
| GET | /api/log/query?level&traceId&keyword | **按字段检索**（与逻辑） |
| GET | /api/log/compare | 文本 vs JSON 同一条日志对照 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
# 文本模式：mvn spring-boot:run
# JSON 模式（写 logs/app.json）：mvn spring-boot:run -Dspring-boot.run.profiles=structured
cd web && npm install && npm run dev
```

验证：structured 模式下点「带链路日志」→ 返回 traceId → 检索框输入 traceId → 只出现那两条；点「异常日志」→ 展开行看 `stack_trace` 单字段。

## 六、核心场景说明

### 6.1 字段级配方（logback-spring.xml）

```xml
<encoder class="net.logstash.logback.encoder.LoggingEventCompositeJsonEncoder">
    <providers>
        <timestamp/><logLevel/><loggerName/><threadName/><message/>
        <mdc/>          <!-- MDC 的 traceId/userId 自动成字段 -->
        <arguments/>    <!-- StructuredArguments.kv 业务字段 -->
        <stackTrace/>   <!-- 多行异常栈 → 单字段，不炸 JSON -->
    </providers>
</encoder>
```

与 LogstashEncoder 取舍：全量字段开箱即用 vs 字段名/格式完全可控（日志规范团队选 Composite）。

### 6.2 MDC 与 StructuredArguments 分工

- **MDC** 放上下文（traceId/userId，一次请求内所有日志共享，Filter 里 set）
- **StructuredArguments.keyValue** 放本条日志特有业务字段（orderId/amount）——`log.info("订单支付成功 {}", kv("order_id", id))`，字段独立可检索、message 仍人类可读。

### 6.3 多行异常栈

`log.error("...", e)` 的栈在 JSON 里是**单个 `stack_trace` 字段**（内部 \n 转义），整行日志仍是一行合法 JSON——ELK 按行采集不炸、栈可整体检索。

## 七、八股速记

1. **文本 vs 结构化**：grep 正则 vs 字段过滤/聚合；日志的消费方是机器时 JSON 是刚需。
2. **双 encoder**：LogstashEncoder 开箱即用；Composite 字段级可控（本章节选了 Composite 并注释对比）。
3. **MDC vs StructuredArguments**：上下文字段 vs 本条业务字段，两者都是平级 JSON 字段但语义不同。
4. **多行栈**：stack_trace 单字段 + 单行输出，是 JSON 日志可用的前提。
5. **ELK pipeline**：Filebeat 采集 → Logstash/ingest 解析 → ES 索引 → Kibana 检索；本章用文件+接口模拟了采集后的检索层。
6. **何时别结构化**：本地开发（文本可读）、超高频日志（encoder 序列化开销）——profile 切换即双形态的原因。
7. **日志规范**：字段 snake_case、级别语义统一（INFO 业务/WARN 可恢复/ERROR 需处理）、敏感字段脱敏（呼应 37 章 %replace）。
8. **logback 版本兼容**：logstash-encoder 7.4 要 logback 1.3+；Boot 2.7（logback 1.2）用 7.2——兼容性坑已踩并写进测试。

详见 **docs/json-logging-design.md**。

## 八、测试验证

```bash
mvn clean test   # 8 例：编码 3（真实 LogstashEncoder 编码验证 JSON 可解析/MDC 成字段/异常栈单行）+ 配置锁定与检索 3 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

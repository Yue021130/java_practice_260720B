# 第55章：日志异步写入优化实战（AsyncAppender，别让日志拖垮接口）

## 一、业务背景

高并发接口的日志是隐形吞吐杀手：同步日志的 IO 在业务线程上，每行日志一次系统调用 + 写文件锁竞争，QPS 越高越拖垮接口。本章依据 `docs/` 原文档，把 **sync / async 两种 profile 的同一业务方法**放在同一工程实测对照，加上 AsyncAppender 三个队列参数的语义。

> 与 37/50/51 章关系：37 讲 traceId、50 讲 JSON 结构化、51 把 AsyncAppender 当告警基建；本章是 AsyncAppender 的性能工程专项。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + logback AsyncAppender |
| 压测 | 应用内线程池（如实：不经 HTTP，只测日志路径开销） |
| 存储 | MyBatis-Plus + MySQL 8.0 |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
55-async-logging-practice/
├── pom.xml
├── docs/（原文档 + async-logging-design.md + sql/schema.sql）
├── src/main/java/com/example/alg/
│   ├── AlgApplication.java
│   ├── lab/                          # 【核心】
│   │   ├── BusinessService.java      # 业务模拟（N 行日志 + sleep）
│   │   └── BenchmarkService.java     # 压测器（并发调业务 + TPS/P95 统计）
│   └── controller/LabController.java
├── src/main/resources/logback-spring.xml   # 双 profile：sync 同步 / async AsyncAppender
└── web/                               # 压测实验室：参数 + 结果表 + 参数说明卡
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/lab/benchmark?threads=&logLines=&workMs= | 压测：返回 TPS/平均耗时/P95 |
| GET | /api/lab/mode | 当前日志模式（sync/async）+ 切换说明 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql

# 同步模式（对照组）
mvn spring-boot:run
# 异步模式（实验组）
mvn spring-boot:run -Dspring-boot.run.profiles=async

cd web && npm install && npm run dev
```

实验：同一组参数（50 并发 × 10 行日志 × 5ms 业务耗时）在两种模式下各压一次，对比 TPS 与 P95——异步模式下日志路径的 IO 与锁竞争被后台线程承担，业务线程的可用吞吐更高。

## 六、核心场景说明

### 6.1 同步日志为什么拖垮接口

每行日志在业务线程上：系统调用（write）+ 文件锁竞争 + 磁盘 IO 等待。50 并发 × 每请求 10 行日志 = 每秒 500 行写盘，业务线程被 IO 拖住——吞吐的上限不是 CPU 而是磁盘。

### 6.2 AsyncAppender 原理

```
业务线程 → [队列] → 后台线程 → 写盘
          （只入队，微秒级）  （IO 全在后台）
```

业务线程把日志事件丢进有界队列就返回，写盘由独立线程承担。队列满时的行为由 neverBlock 决定：true=直接丢（保业务）、false=阻塞调用线程（保日志）。生产选 true——日志可以丢，业务不能卡。

### 6.3 三个队列参数

| 参数 | 语义 | 取舍 |
| --- | --- | --- |
| queueSize | 缓冲容量 | 越大越扛突发，内存占用与丢弃延迟越高 |
| discardingThreshold | 队列达到该比例时丢 TRACE/DEBUG/INFO | 0=不丢，只留 WARN/ERROR 保关键 |
| neverBlock | 队列满时是否阻塞调用线程 | true 保业务 / false 保日志 |

## 七、八股速记

1. **同步日志慢在哪**：IO 系统调用 + 文件锁竞争都在业务线程，QPS 越高越明显。
2. **AsyncAppender 原理**：业务线程入队、后台线程写盘；队列是背压边界。
3. **neverBlock=true 的丢日志边界**：队列满直接丢——生产必选，审计日志除外。
4. **压测口径**：应用内自调用只反映日志路径开销；生产级压测打真实 HTTP 接口。
5. **日志量规划**：每请求行数 × QPS = 每秒日志行数；超过磁盘写入上限就得异步 + 级别过滤。
6. **级别与异步组合**：DEBUG 异步（量大不心疼）、ERROR 同步（关键现场必须落盘）。
7. **与结构化日志组合**：JSON 化 + AsyncAppender 是生产日志的标配组合（50 章的字段配方 + 本章的异步写盘）。

详见 **docs/async-logging-design.md**。

## 八、测试验证

```bash
mvn clean test   # 5 例：压测器 2（TPS 计算/耗时反映业务时延）+ 配置锁定 1（双 profile + 三参数齐全）+ 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

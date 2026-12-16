# 第46章：批量消息推送优化实战（分片 + 线程池 + 异步，百万级推送的内存控制）

## 一、业务背景

「给全量用户推一条公告」——`selectList` 把 100 万用户全捞进内存再逐个推送，堆直接爆炸。本章依据 `docs/` 原文档，把防爆炸的三件套落到同一工程：**范围分片**（无深分页）+ **有界线程池**（背压）+ **逐片加载**（内存 O(片大小)），配 sleep 控速的**限速器**保护下游网关，并用 naive 全量加载做内存对照。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + 有界线程池 |
| 分片 | 范围分片（`WHERE id BETWEEN ? AND ?`，主键区间扫描） |
| 限速 | RateLimiter（sleep 控速，零依赖） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（push_user / push_record） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
46-batch-push-practice/
├── pom.xml
├── docs/（原文档 + batch-push-design.md + sql/schema.sql）
├── src/main/java/com/example/bps/
│   ├── BpsApplication.java
│   ├── push/                          # 【本章核心】
│   │   ├── ShardPlanner.java          # 范围分片（无重叠无遗漏）
│   │   ├── PushService.java           # 分片推送 + naive 对照 + 用户生成
│   │   ├── RateLimiter.java           # sleep 控速限速器
│   │   └── PushProgress.java          # 进度计数（前端轮询）
│   └── controller/PushController.java
└── web/                               # 推送实验室：生成 → 分片推送进度 → naive 对照
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/push/sharded | **分片推送**（片大小/限速可调，返回 taskId） |
| POST | /api/push/naive | 全量加载对照（内存 O(总量)，带保护上限） |
| GET | /api/push/progress | 推送进度（percent/pushed/failed/峰值内存） |
| POST | /api/push/generate-users | 分批生成目标用户 |
| GET | /api/push/generate-users/progress | 生成进度 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验：① 生成 10 万用户 → ② 分片推送（观察峰值内存与总量无关）→ ③ 生成 50 万再推（峰值仍不变）→ ④ naive 对照看「加载即涨」的内存增量。

## 六、核心场景说明

### 6.1 内存预算（本章核心公式）

任意时刻堆内驻留 = 当前片（片大小条用户）+ 在途片（线程池容量 × 片大小）+ 结果批量缓冲（500 条）——**全部 O(配置)**，与总量 100 万还是 1 个亿无关。naive 是 O(总量)，100 万用户对象轻松数百 MB。

### 6.2 分片策略选型

| 策略 | SQL | 问题 |
| --- | --- | --- |
| 数量分片 | `LIMIT n OFFSET m` | 深分页越翻越慢（43 章八股） |
| **范围分片（本章）** | `WHERE id BETWEEN ? AND ?` | 主键区间扫描，无深分页；片间无重叠无遗漏 |
| 哈希分片 | `WHERE hash(id) % N = k` | 多实例并行切片友好，单机不如范围直观 |

### 6.3 背压（有界队列 + CallerRuns）

线程池队列容量 200 片 + CallerRunsPolicy：下游慢/处理慢时提交线程自己跑——**天然降速**，而不是无限堆积把内存吃光。这是「异步不爆炸」的关键：异步化的前提是下游缓冲必须有界。

### 6.4 限速器

每工作线程持一个 RateLimiter：take() 保证间隔 ≥ 1/rate 秒。sleep 控速零依赖、阻塞即背压；需要突发吞吐时换 Guava RateLimiter（令牌桶）。

## 七、八股速记

1. **内存爆炸根因**：全量加载 O(总量)；解法永远是「分而治之」——切片 + 逐片处理。
2. **分片三策略**：范围（推荐，主键连续时）/ 数量（深分页问题）/ 哈希（多实例并行）。
3. **背压**：有界队列 + CallerRuns；异步系统无界缓冲 = 定时炸弹。
4. **限速**：sleep 控速（简单/阻塞即背压）vs 令牌桶（突发吞吐）；按下游容量选型。
5. **与 MQ 削峰的区别**：进程内分片是单机优化；跨实例/削峰填谷/失败重试上 MQ。
6. **下游保护**：限速 + 熔断 + 失败重试 + 死信，四件套。
7. **结果落库**：批量 500/批，防逐条插入放大。
8. **进度可观测**：AtomicLong + 轮询足够单机；集群换 Redis。

详见 **docs/batch-push-design.md**。

## 八、测试验证

```bash
mvn clean test   # 12 例：分片 5（整除/余数/单条/无缝衔接/非法参数）+ 限速 3 + 进度与naive保护 4
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

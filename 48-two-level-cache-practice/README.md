# 第48章：Redis + Caffeine 二级缓存生产化实战（热数据本地、冷数据 Redis）

## 一、与第 33 章的关系（先读这段）

两章用同一套技术（Caffeine + Redis 二级缓存），但定位不同——**33 章是教学版，本章是生产版**：

| 维度 | 33 章（教学版） | 本章（生产版 v2） |
| --- | --- | --- |
| 热冷分层 | L1 固定短 TTL 静态双写 | **淘汰驱动**：Caffeine TinyLFU + expireAfterAccess，热数据自然留本地、冷数据自然只剩 Redis |
| 多实例一致性 | 无（单机） | **失效广播**：Redis pub/sub，写操作广播让所有实例清 L1 |
| 预热 | 无 | **热度 TopN 预热**（view_count 排序选品） |
| 观测 | 命中计数 | Caffeine recordStats 命中率 + L1 容量 + 广播收发计数 |
| 实现方式 | 自研 Spring Cache 的 Cache 接口 | 直接编排 HotColdCache（不套 Cache 抽象，更直白） |

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + Caffeine（TinyLFU）+ Redis（缓存 + pub/sub 广播） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（biz_product 带 view_count 热度列） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
48-two-level-cache-practice/
├── pom.xml
├── docs/（原文档 + two-level-cache-v2.md + sql/schema.sql）
├── src/main/java/com/example/tlc/
│   ├── TlcApplication.java
│   ├── cache/                         # 【本章核心】
│   │   ├── HotColdCache.java          # L1 Caffeine(淘汰驱动) + L2 Redis，逐条注释热冷语义
│   │   └── CacheManager.java          # 写路径四步 + 失效广播监听 + 预热
│   ├── config/RedisConfig.java        # JSON RedisTemplate + pub/sub 监听容器
│   └── service|controller（Product 业务 + 缓存监控端点）
└── web/                               # 商品页（查/改/发广播）+ 缓存监控页（命中率/容量/收发计数）
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| GET | /api/product/{id} | 详情（L1→Redis→DB→回填 L1 变热） |
| GET | /api/product/page | 分页（**不走缓存**——列表写频繁命中率低，缓存边界注释） |
| PUT | /api/product | 更新（DB → 删本地 L1+Redis → 失效广播） |
| POST | /api/product/{id}/evict-broadcast | 只发广播（双开页面演示多实例一致性） |
| GET | /api/product/cache/stats | L1 命中率/容量/广播收发计数 |
| POST | /api/product/cache/warmup | 热度 TopN 预热 |

## 五、运行方式

```bash
# 前置：MySQL 8.0 + Redis
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

验证热冷分层：① 详情页反复查同一商品 → 缓存监控 L1 命中率趋近 100；② 查一堆不同商品 → L1 容量涨、命中率摊薄（冷数据被淘汰只剩 Redis）；③ 编辑商品 → 另一浏览器窗口的缓存监控页「已收失效广播」+1。

## 六、核心场景说明

### 6.1 热冷分层（本章招牌）

「热数据本地、冷数据 Redis」**不是代码写死的**——首次访问回填 L1（变热），高频访问 TinyLFU 把它留在本地，低频访问被 expireAfterAccess/容量淘汰自然清出 L1（变冷只剩 Redis）。容量压力总由 L1 兜，本地内存与数据总量解耦。

### 6.2 失效广播（多实例一致性）

```
实例 A 写：更新 DB → 删 A 的 L1 → 删 Redis → PUBLISH cache:evict "product:42"
实例 B：订阅收到 → 删 B 的 L1（不动 Redis）
```

把不一致窗口从「TTL 分钟级」压到「广播毫秒级」。**可靠性边界**：pub/sub 断线期间消息丢失，广播是优化非保证——L1 过期与 L2 TTL 抖动是底线兜底。

### 6.3 预热

`POST /cache/warmup?topN=20`：按 view_count 选 TopN → 逐个加载进 L1。大促前/重启后手动触发；生产可配启动钩子 + 定时复核。

## 七、八股速记

1. **热冷分层两实现**：写死分层（33 章）简单直观；淘汰驱动（本章）把裁决交给 TinyLFU，内存效率更优。
2. **一致性光谱**：TTL 兜底（分钟级脏窗口）→ 失效广播（毫秒级，可能丢）→ binlog/Canal 同步（最终一致强保障，复杂度高）。按业务容忍度选。
3. **TinyLFU 为什么适合热点**：准入窗口 + 频次素描，新热点能快速晋升、冷数据快速驱逐——比 LRU 抗扫描。
4. **预热**：选品（热度/人工清单）+ 时机（启动/定时/大促前）+ 限流加载防击穿 DB。
5. **多实例一致性清单**：广播必发、订阅必注册、TTL 兜底、监控收发计数（收发不平衡=订阅断了）。
6. **三问题落点**：击穿由 L1 短过期 + 单飞注释（33 章详解）；穿透用空值占位；雪崩靠 Redis TTL 抖动（本章 put 已带）。
7. **pub/sub 的边界**：fire-and-forget，不持久不确认；强可靠场景换 Stream 或 MQ。

详见 **docs/two-level-cache-v2.md**。

## 八、测试验证

```bash
mvn clean test   # 11 例：热冷分层 5（回填/L1-only 失效/两级清/TTL 抖动/双 miss）+ 广播 4 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

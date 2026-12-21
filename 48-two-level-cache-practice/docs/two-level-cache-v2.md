# 二级缓存生产化 v2 设计文档（第48章配套）

> 依据 `docs/第59篇：Redis ＋ Caffeine二级缓存实战——热数据本地缓存，冷数据Redis.html` 落地。
> 与 33 章教学版的对照见 README 开篇表格，本文档只讲 v2 的三件事。

## 一、淘汰驱动的热冷分层

```
访问 1 次：L1 miss → Redis hit → 回填 L1        （冷 → 温）
访问 N 次：L1 hit ×(N-1)                          （温 → 热，TinyLFU 晋升保护）
不再访问：expireAfterAccess(10min) / 容量淘汰       （热 → 冷，从 L1 消失，Redis 仍在）

L1 = Caffeine.newBuilder()
      .maximumSize(10_000)            // 容量墙：本地内存与总量解耦
      .expireAfterAccess(10, MINUTES) // 时间墙：冷数据自动退场
      .recordStats()
      .build();
```

关键认知：「热/冷」是**访问行为的属性**，不是数据的固定属性——同一商品大促时是热的、过后是冷的。淘汰驱动让这层语义自动生效，无需维护「热名单」。

## 二、失效广播链路

```
实例 A 写路径（CacheManager.evictWithBroadcast）：
  ① cache.evictLocal(key)   → 删 A 的 L1 + 删 Redis
  ② convertAndSend("cache:evict", "product:42")
实例 B（EvictBroadcastListener）：
  收到 "product:42" → 按冒号解析 → cache.evictL1Only(key) → 只清本地不动 Redis
```

**设计要点**：
- 广播消息带 cacheName 前缀，一个频道服务多个缓存区。
- 收方只清 L1——Redis 在步骤①已被写方删掉，收方再删就是竞态。
- 计数器（published/received）不对称即报警：published 涨 received 不涨 = 订阅断线。

**可靠性边界**：Redis pub/sub 不持久、不确认；订阅者断线期间的消息丢失。故一致性底线仍是 TTL（L1 expireAfterAccess + L2 TTL 抖动），广播把脏窗口从分钟压到毫秒。

## 三、预热

```
POST /api/product/cache/warmup?topN=20
  → SELECT ... ORDER BY view_count DESC LIMIT 20   （热度选品）
  → 逐个 detail() 加载（走缓存逻辑：Redis miss → DB → 回填 L1）
```

选品依据可替换：人工清单、昨日 PV Top、大促商品表。加载走 `detail()` 而非直塞缓存，保证与正常读路径同构（计数、回填一致）。

## 四、生产 Checklist

- [ ] L1 容量与 expireAfterAccess 按堆预算调参（1 万条 × 对象大小 ≈ 占用估算）
- [ ] 失效广播收发计数接监控，不对称告警
- [ ] 写路径评审：所有更新必须走 evictWithBroadcast（漏广播 = 脏数据）
- [ ] 预热限流：大批量预热分批 sleep，防 DB 瞬时打满
- [ ] 订阅容器断线重连（Spring 默认自动恢复，验证过再信）
- [ ] 强一致业务（库存/余额）不走缓存读——本章方案服务读多写少展示类数据

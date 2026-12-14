# 锁机制对照设计文档（第45章配套）

> 依据 `docs/第66篇：乐观锁 vs 悲观锁实战——MyBatis-Plus @Version 用法及ABA问题.html` 落地。
> 04 章单点演示过乐观锁插件，本文档聚焦三方式对照与 ABA，不重复基础。

## 一、三方式时序对照

```
无锁（丢更新）：
  T1: READ stock=10          T2: READ stock=10
  T1: UPDATE stock=9 (写覆盖)
                             T2: UPDATE stock=9 (基于旧值 10 减 1，T1 的扣减丢失)

乐观锁（检出冲突）：
  T1: READ stock=10, v=1     T2: READ stock=10, v=1
  T1: UPDATE ... WHERE v=1 → OK, v=2
                             T2: UPDATE ... WHERE v=1 → 0 行（v 已变），重试读 v=2 再扣

悲观锁（串行化）：
  T1: SELECT ... FOR UPDATE (持有行锁)
                             T2: SELECT ... FOR UPDATE (阻塞，等 T1 提交)
  T1: UPDATE → COMMIT (锁释放) → T2 获得锁继续
```

## 二、@Version 插件的生效边界（易踩坑）

`OptimisticLockerInnerInterceptor` 只拦截 MyBatis-Plus 方法链（`updateById`、`update(entity, wrapper)`）。**手写 `@Update` SQL 插件不拦**——本章三条 SQL 全是手写（为了让三条对照 SQL 并排可见），所以乐观锁那条自己拼了 `AND version = #{version}`。生产若混用两种写法，手写路径漏拼 version = 乐观锁形同虚设。

## 三、重试状态机

```
扣减请求
   │
   ▼
读 stock + version
   │
   ▼
UPDATE ... WHERE version = 读到的值
   │影响行数
   ├─ 1 ────────────────→ 成功，返回（attempts=N）
   ├─ 0 且 attempts < 5 ─→ 退避 10ms×2^(n-1)（封顶 500ms）→ 重读重试
   ├─ 0 且 attempts = 5 ─→ 放弃：返回失败（业务层降级/补偿/告警）
   └─ 库存不足 ───────────→ 业务失败：一次都不重试
```

冲突率与吞吐的关系：并发越高冲突越多，重试次数越多，总吞吐下降——这是乐观锁「无锁」的代价上限；冲突率持续 >20% 应改悲观锁或队列串行化。

## 四、ABA 的边界

| 场景 | ABA 是否有害 | 理由 |
| --- | --- | --- |
| 业务数值（库存/余额） | 通常无害 | 语义是「当前值」，中间变过又改回不影响最终一致 |
| 版本号机制下 | 天然免疫 | version 单调递增，任何成功更新都留痕 |
| 指针/引用交换（无 GC 语义的语言、对象池复用） | 有害 | 对象被替换又放回，按指针判断「没变」是错的 |

Java 业务系统基本只在第一种场景活动，`AtomicStampedReference` 是留给第二种场景的。

## 五、生产 Checklist

- [ ] 所有并发写路径明确加锁策略（乐观/悲观/原子 SQL/Lua），代码评审红线
- [ ] 手写 UPDATE 必须拼 version（插件不拦）
- [ ] 乐观锁重试限次 + 退避 + 业务失败不重试
- [ ] 库存扣减幂等：请求号唯一约束防重扣
- [ ] FOR UPDATE 确认走索引（EXPLAIN 验证），防锁升级成表锁
- [ ] 热点库存（秒杀）走 Redis Lua 原子扣减，DB 只做最终落账

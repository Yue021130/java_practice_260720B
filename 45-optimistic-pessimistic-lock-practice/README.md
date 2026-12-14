# 第45章：乐观锁 vs 悲观锁实战（MyBatis-Plus @Version 用法及 ABA 问题）

## 一、业务背景

两个事务同时扣库存：都读到 stock=10 → 都执行 -1 → 最终结果 9——一次扣减无声丢失，这就是**丢失更新**。本章依据 `docs/` 原文档，用并发实证矩阵把三种修法摆在一起：无锁（反面，丢更新铁证）、`@Version` 乐观锁 + 限次退避重试（生产推荐）、`SELECT ... FOR UPDATE` 悲观锁（正确但串行化），外加 **ABA 问题专项**——版本号为什么天然免疫 ABA。

> 04 章单点演示过乐观锁插件，本章不复读，聚焦**三方式对照 + 重试策略 + ABA**。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + MyBatis-Plus（OptimisticLockerInnerInterceptor） |
| 悲观锁 | 手写 `SELECT ... FOR UPDATE`（@Select 注解 SQL） |
| 并发实证 | 线程池 + CountDownLatch 齐射（ready/fire 二段触发最大化竞争） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（stock 表） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
45-optimistic-pessimistic-lock-practice/
├── pom.xml
├── docs/（原文档 + lock-compare-design.md + sql/schema.sql）
├── src/main/java/com/example/lkp/
│   ├── LkpApplication.java
│   ├── config/MyBatisPlusConfig.java   # 【关键】OptimisticLockerInnerInterceptor + 生效边界注释
│   ├── entity/Stock.java               # @Version 字段
│   ├── mapper/StockMapper.java         # 三条手写 SQL（无锁/乐观/悲观）逐条注释
│   ├── lock/StockDeductService.java    # 【核心】三方式 + 限次退避重试 + 并发矩阵 + ABA 演示
│   └── controller/StockController.java
└── web/                                # 锁实验室：库存轮询/单扣三方式/并发对照表/ABA 演示
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| GET | /api/stock/{id} | 当前库存/版本号 |
| POST | /api/stock/{id}/deduct-none | 无锁扣减（反面） |
| POST | /api/stock/{id}/deduct-optimistic | 乐观锁 + 重试（返回尝试次数） |
| POST | /api/stock/{id}/deduct-pessimistic | 悲观锁 FOR UPDATE |
| POST | /api/stock/deduct/concurrent?mode=&threads= | **并发实证矩阵** |
| POST | /api/stock/{id}/aba-demo | ABA 检出演示 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql   # 建库 + 演示商品（库存 1000，版本 0）
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验步骤：① 看库存 1000 → ② 并发实验 100 线程跑 NONE——最终库存还剩 900+（只扣了个位数，丢失更新铁证）→ ③ 重置库存 `UPDATE stock SET stock=1000, version=0 WHERE id=1` 后跑 OPTIMISTIC——成功数≈100、version +100 → ④ 再重置跑 PESSIMISTIC——全部成功但耗时明显更长 → ⑤ ABA 演示看版本号检出。

## 六、核心场景说明

### 6.1 三条 SQL 对照（StockMapper，逐条注释）

```sql
-- 无锁（反面）：单条原子但「读 stock → 判断 → 减」整体不原子
UPDATE stock SET stock = stock - 1 WHERE id = ? AND stock > 0

-- 乐观锁：version 参与 WHERE——「我读到的版本没被动过」才成功；影响 0 行=冲突
UPDATE stock SET stock = stock - 1, version = version + 1
WHERE id = ? AND stock > 0 AND version = ?

-- 悲观锁：先给行加排他锁，其他事务阻塞（必须在事务内，锁随事务释放）
SELECT ... FROM stock WHERE id = ? FOR UPDATE
```

### 6.2 重试策略（生产推荐姿势）

冲突 ≠ 失败：`deductOptimisticWithRetry` 限次 5 次 + 指数退避（10→20→40→80→160ms，封顶 500）。无限自旋会把数据库打爆；**业务失败（库存不足）与并发冲突严格区分**——前者一次都不重试。

### 6.3 并发实证矩阵（concurrentDeduct）

CountDownLatch 二段触发（ready 全部线程就位 → fire 齐射）最大化竞争，返回成功数/失败数/最终库存/耗时。无锁行的「成功数 ≪ 线程数」与乐观锁行的「成功数 ≈ 线程数、version +N」构成直接对照。

### 6.4 ABA：版本号天然免疫

线程1读到 v=1；线程2 把库存改了又改回（A→B→A，v 已到 3）；线程1 拿 v=1 提交必然冲突——**中间一切变化都留在版本号里**。纯值的 CAS 检不出 ABA（值没变），业务字段场景影响通常可控，真正要小心的是指针/结构交换（无引用语义的复用）。

## 七、八股速记

1. **丢失更新三修法**：SQL 原子化（场景受限）/ 乐观锁（高并发低冲突首选）/ 悲观锁（冲突率高或临界区长）。
2. **@Version 原理**：插件在 updateById 时自动拼 `version=旧值` 条件、`SET version=version+1`；**只拦 MP 方法链**，手写 @Update SQL 要自己拼。
3. **重试设计**：限次 + 退避；区分业务失败与并发冲突；冲突率>20% 时改悲观或异步串行。
4. **FOR UPDATE**：行锁随事务释放（必须 @Transactional）；锁范围按索引走，没走索引会变表锁（噩梦）；死锁靠统一加锁顺序规避。
5. **ABA**：版本号天然免疫；纯 CAS 在指针/结构场景有风险，业务数值场景影响可控。
6. **MVCC 共存**：InnoDB 读走快照不加锁，悲观锁只管写——读多写少场景悲观锁也没那么可怕。
7. **扣减幂等**：乐观锁防并发，防重扣还要请求号唯一约束（网络重试/重复点击）。
8. **选型表**：读多写少+低冲突→乐观；写密集+冲突高→悲观或队列串行化；库存热点→Redis Lua 原子扣减兜底。

详见 **docs/lock-compare-design.md**。

## 八、测试验证

```bash
mvn clean test   # 9 例：重试策略 4（冲突后成功/超限放弃/业务失败不重试/退避计算）+ 并发聚合与 ABA 3 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

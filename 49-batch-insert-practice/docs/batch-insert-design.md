# 批量插入设计文档（第49章配套）

> 依据 `docs/第57篇：批量插入与更新的最佳实践——MyBatis-Plus批处理 ＋ rewriteBatchedStatements ＋ 分批提交实测对比.html` 落地。

## 一、三方式时序

```
LOOP：     client → INSERT #1 → INSERT #2 → ... → INSERT #N        （N 次往返）
FOREACH：  client → INSERT ... VALUES (...),(...) ... [500 值]  ×(N/500) 段
JDBC_BATCH：client → batch(1000) ──驱动重写──▶ INSERT ... 多值 ×(N/1000) 次发送
                ↑ 仅当 rewriteBatchedStatements=true；false 时退回 LOOP 形态
```

## 二、rewriteBatchedStatements 原理

JDBC 规范里 batch 是「客户端累积、发送时逐条 execute」的语义。MySQL 驱动的 `rewriteBatchedStatements=true` 是对该语义的**驱动级优化**：发送前把同模板的 batch 语句重写为一条多值 SQL。

| URL 参数 | batchUpdate 实际发送 | 性能 |
| --- | --- | --- |
| false（默认） | N 条单条 INSERT | ≈ LOOP |
| true | N/批大小 条多值 INSERT | ≈ FOREACH |

结论：**用 batch 必须开这个参数**，否则只是客户端攒了一堆单条语句。MP `saveBatch` 底层同为 JDBC batch，一样吃这个参数。

## 三、FOREACH 段大小推导

```
max_allowed_packet（默认 64MB，部分环境 4MB/16MB）
段大小 ≤ (上限 × 1/2) / 单行 SQL 长度
单行 SQL 长度 ≈ 字段内容和 + 元数据开销（每行约 10~50 字节）
例：行宽 200 字节 → 段大小安全线 ≈ 64MB×0.5 / 250 ≈ 13 万行；取 500~1000 行留足余量且避免大事务
```

段大小同时是事务粒度与 redo 压力的调节阀。

## 四、生产 Checklist

- [ ] JDBC URL 配 rewriteBatchedStatements=true（有测试锁定）
- [ ] 批量写走 FOREACH 或 JDBC_BATCH，逐条仅用于小批量/需逐条明细场景
- [ ] FOREACH 段大小按行宽与 max_allowed_packet 推算并留余量
- [ ] 百万级分批事务：子批边界=事务边界，子批大小 500~2000
- [ ] 批量更新/upsert 同理（ON DUPLICATE KEY UPDATE 适合存在即更新）
- [ ] 实测对比前 TRUNCATE 对齐环境——本工程 benchmark 已内置

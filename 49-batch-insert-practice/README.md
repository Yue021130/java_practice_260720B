# 第49章：批量插入与更新最佳实践实战（MP 批处理 + rewriteBatchedStatements + 分批提交实测对比）

## 一、业务背景

导入 1 万条数据，有人写循环逐条 insert 跑几十秒，有人用 `batchUpdate` 却发现「开了 batch 还是慢」。本章依据 `docs/` 原文档，把三种批量方式放进同一工程实测对比，并讲清那个最容易被漏掉的参数——`rewriteBatchedStatements`。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + MyBatis-Plus + JdbcTemplate batchUpdate |
| 核心参数 | JDBC URL `rewriteBatchedStatements=true`（yml 已配 + 测试锁定） |
| 存储 | MySQL 8.0（log_record 实测表） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
49-batch-insert-practice/
├── pom.xml
├── docs/（原文档 + batch-insert-design.md + sql/schema.sql）
├── src/main/java/com/example/bip/
│   ├── BipApplication.java
│   ├── batch/                         # 【本章核心】
│   │   ├── BatchInsertService.java    # LOOP / FOREACH / JDBC_BATCH 三方式 + benchmark 聚合
│   │   └── InsertSegmenter.java       # 批次切分纯函数
│   └── controller/BatchController.java
└── web/                               # 批处理实验室：三方式对比表 + 两说明卡
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/batch/loop?count= | LOOP 逐条（反面教材） |
| POST | /api/batch/foreach?count=&segmentSize= | FOREACH 多值 INSERT（500/段） |
| POST | /api/batch/jdbc-batch?count=&subBatchSize= | **JDBC_BATCH**（1000/子批） |
| POST | /api/batch/benchmark?count= | 三种方式顺序对比（自动 TRUNCATE 对齐环境） |
| GET | /api/batch/stats | 最近一次对比结果 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验：批处理实验室选 1 万条点「跑完整对比」——预期 LOOP 秒级、FOREACH 与 JDBC_BATCH 百毫秒级，vs LOOP 列 10 倍起步。

## 六、核心场景说明

### 6.1 三方式原理对比

| 方式 | 网络往返 | 单 SQL 大小 | 事务粒度 |
| --- | --- | --- | --- |
| LOOP | N 次 | 小 | 逐条（自动提交时） |
| FOREACH | N/段数 次 | 大（受 max_allowed_packet 限） | 单事务（大） |
| JDBC_BATCH | N/子批数 次 | 驱动重写后中等 | 单事务（子批 flush） |

### 6.2 rewriteBatchedStatements（本章核心参数）

MySQL 驱动默认 **false**：此时 `batchUpdate` 只是把逐条 execute 攒在客户端，发送时仍一条一条发——和 LOOP 一样慢。URL 加 `rewriteBatchedStatements=true` 后，驱动把 batch **重写成多值 INSERT 一次发送**。本工程 yml 已配，且有 `RewriteBatchedStatementsConfigTest` 锁定防回归——删了这个参数测试会红。

### 6.3 分批提交取舍

- **全量单事务**（本章默认，万级）：redo 集中、锁持有久、回滚粒度=全量。
- **子批事务**（每 1000 条 commit，百万级推荐）：回滚粒度=子批，代价是子批间无原子性。
- **逐条自动提交**：redo 最碎、往返最多，基本不用。

## 七、八股速记

1. **三方式对比**：往返次数是主矛盾——LOOP N 次、FOREACH/JDBC_BATCH N/批大小次。
2. **rewriteBatchedStatements**：默认 false 是「开了 batch 还是慢」的头号原因；MySQL 特有。
3. **max_allowed_packet**：FOREACH 段大小上限的来源——行宽 × 段条数 < 上限 1/2 留余量。
4. **MP saveBatch 底层**：就是 JDBC batch（SqlSession flushStatements），同样吃 rewriteBatchedStatements 参数。
5. **批量更新同理论**：UPDATE 的 batch 同样受益；ON DUPLICATE KEY UPDATE 适合 upsert 场景。
6. **逐条何时是对的**：小批量（几十条）/需要逐条结果（部分成功部分失败要明细）/触发器依赖单行语义。
7. **性能数量级预期**：万级 LOOP 秒级 vs BATCH 百毫秒级；十万级差距拉到 1~2 个数量级。
8. **实测纪律**：对比前 TRUNCATE 对齐、同一份数据、同事务粒度——否则数字没有可比性。

详见 **docs/batch-insert-design.md**。

## 八、测试验证

```bash
mvn clean test   # 12 例：切分 4 + 三方式执行 5（分段次数/batchUpdate 次数/逐条次数/benchmark 聚合/吞吐估算）+ 配置锁定 1 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

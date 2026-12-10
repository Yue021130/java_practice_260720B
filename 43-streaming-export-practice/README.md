# 第43章：千万级数据导出优化实战（游标查询 + 流式处理 + 内存友好）

## 一、业务背景

运营说「把订单表导个 Excel」，开发一写 `selectList(null)` 服务就 OOM——这是大表导出最经典的翻车现场。本章依据 `docs/` 原文档，把三种导出方式放在同一工程里正反对照，用**内存峰值实测**讲清为什么游标流式是生产答案：

| 方式 | 原理 | 内存 | 暴露的问题 |
| --- | --- | --- | --- |
| naive 全量加载 | `selectList` 全表进内存再写 | 随总量线性增长，OOM 之源 | 反面教材，带 5 万行保护上限 |
| paged 分页循环 | 每页 1000 循环 offset 查询 | 恒定 | 深分页越翻越慢（OFFSET 扫描行数线性增长） |
| **stream 游标流式（主角）** | MyBatis `Cursor` + `fetchSize=MIN_VALUE` + 逐行写响应流 | **恒定 O(批大小)** | 长事务/连接占用（背压的隐性成本） |

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + MyBatis Cursor（流式协议） |
| 对比观测 | MemoryObserver（Runtime 采样，导出前后峰值增量） |
| 导出格式 | CSV（RFC 4180 转义 + UTF-8 BOM，Excel 直接打开） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0 |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
43-streaming-export-practice/
├── pom.xml
├── docs/（原文档 + streaming-export-design.md + sql/schema.sql）
├── src/main/java/com/example/exp/
│   ├── ExpApplication.java
│   ├── export/                        # 【本章核心】
│   │   ├── ExportService.java         # 三种导出方式 + 数据生成 + 对比统计
│   │   ├── CsvWriter.java             # 逐行写 + 每 N 行 flush（流式的物理基础）
│   │   └── MemoryObserver.java        # 内存峰值采样
│   ├── mapper/OrderMapper.java        # streamAll() 游标查询（三要素注释）
│   └── controller/ExportController.java
└── web/                               # 导出实验室：生成数据 → 三方式下载 → 对比表
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| GET | /api/export/stream | **游标流式导出 CSV**（边查边写，内存恒定） |
| GET | /api/export/paged | 分页循环导出（对照，看后端日志每页耗时递增） |
| GET | /api/export/naive | 全量导出（5 万行保护上限） |
| POST | /api/export/generate?count= | 分批生成测试数据（异步，返回 jobId） |
| GET | /api/export/generate/progress?jobId= | 生成进度轮询 |
| GET | /api/export/stats | 三种方式最近一次耗时/峰值内存对比 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验步骤：① 生成 10 万条 → ② 依次点三种导出下载 → ③ 看对比表：naive 若行数超上限会被拒绝；paged 耗时随页码递增（后端日志可见每页 ms）；stream 峰值内存恒定。想看 naive 真爆内存？临时改 `NAIVE_MAX_ROWS` 与堆 `-Xmx256m`，生成 100 万条——OOM 现场教学（恢复保护值即可）。

## 六、核心场景说明

### 6.1 游标流式的三要素（MyBatis Cursor）

```java
@Select("SELECT ... FROM biz_order ORDER BY id")
@Options(fetchSize = Integer.MIN_VALUE, resultSetType = ResultSetType.FORWARD_ONLY)
Cursor<Order> streamAll();
```

1. `fetchSize = Integer.MIN_VALUE`：MySQL 驱动整数流式协议（逐行/小批拉取），默认的 `selectList` 是**全缓冲**（驱动把 ResultSet 全读完才返回）——OOM 的根因在这一层；
2. `FORWARD_ONLY`：只进游标是驱动走流式协议的前提；
3. **调用方持有事务**：`@Transactional` 包住整个导出方法——Cursor 依赖连接存活，事务结束连接归还，游标即失效。

### 6.2 逐行写 + 显式 flush

`CsvWriter` 每写 500 行 `flush()` 一次到响应流——内存里只驻留当前批。流式的本质是「生产-消费同速率」：DB 拉一行、写一行、发一行。

### 6.3 背压（隐性成本）

客户端下载慢 → 响应流 TCP 缓冲满 → 写出阻塞 → 拉取变慢 → DB 连接被占用久。`@Transactional` 下这是**长事务**，连接池要够大、下载超时与网关缓冲要配好（代码已设 `X-Accel-Buffering: no` 提示 Nginx 不缓冲）。

## 七、八股速记

1. **OOM 根因**：驱动默认全缓冲 ResultSet，与「用了什么 Excel 库」无关——应用层分批前先问驱动层在干嘛。
2. **深分页**：`LIMIT 1000 OFFSET 500000` 要扫描 50 万行再丢弃——页码越深越慢，游标按主键顺序读不存在此问题。
3. **Cursor 三要素**：fetchSize=MIN_VALUE / FORWARD_ONLY / 事务持有，缺一不可。
4. **长事务风险**：流式导出期间事务与连接全程占用，背压传导到 DB。
5. **背压**：客户端消费速率决定全链路速率，TCP 缓冲是第一道闸门。
6. **CSV vs Excel**：Excel 单sheet 104 万行上限 + POI 内存窗口（SXSSFWorkbook 保持 100 行窗口）；纯数据导出 CSV 最简最省。
7. **组合用法**：EasyExcel（22 章）内部也是分批 + 窗口写——应用层封装好；原生 Cursor 更底层灵活（JOIN/自定义 SQL）。两者常组合。
8. **内存观测**：Runtime 采样看趋势（GC 时机影响绝对值），生产用 Micrometer/MemoryMXBean。

详见 **docs/streaming-export-design.md**。

## 八、测试验证

```bash
mvn clean test   # 10 例：CSV 转义 2 + 游标消费循环 3（行数/空表/flush 间隔）+ naive 保护 2 + 内存观测 1 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

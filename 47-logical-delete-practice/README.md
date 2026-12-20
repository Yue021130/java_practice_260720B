# 第47章：MyBatis-Plus 逻辑删除的坑实战（唯一索引、查询自动过滤、恢复数据）

## 一、业务背景

`@TableLogic` 让删除变成 UPDATE，看似优雅，三个坑在生产里排着队等人踩：删了的数据占着**唯一索引**（重建同名直接冲突）、**查询自动过滤**只作用于 MP 方法链（手写 SQL 把已删数据查出来）、想**恢复数据**时发现 MP 根本查不到已删行。本章依据 `docs/` 原文档把三坑做成可点按的实验室，并给出生产标准答案——**时间戳删除法**。

> 04 章把逻辑删除当功能演示过，本章只讲坑与解法，不复读基础。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + MyBatis-Plus（@TableLogic / 手写 SQL 对照） |
| 核心设计 | 时间戳删除法：`@TableLogic(value="0", delval="UNIX_TIMESTAMP()*1000")` + `uk(username, deleted)` |
| 存储 | MySQL 8.0（account_good 正确设计 / account_bad 反面教材 两张表对照） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
47-logical-delete-practice/
├── pom.xml
├── docs/（原文档 + logical-delete-pitfalls.md + sql/schema.sql）
├── src/main/java/com/example/ldp/
│   ├── LdpApplication.java
│   ├── entity/AccountGood.java        # 【正确设计】deleted=Long 时间戳 + @TableLogic delval 表达式
│   ├── entity/AccountBad.java         # 【反面教材】uk 只有 username，deleted 存 0/1
│   ├── mapper/AccountGoodMapper.java  # 手写 SQL（回收站/恢复/坑②演示——自动过滤不生效的现场）
│   ├── service/AccountLabService.java # 三坑实验：时间戳删除/回收站/恢复校验/两个演示
│   └── controller/AccountLabController.java
└── web/                               # 账号管理（CRUD/回收站/恢复）+ 三坑演示卡片
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| GET | /api/account/list | 活账号（MP 方法链自动过滤） |
| POST | /api/account/create | 创建（同名删除后可重建——时间戳 deleted 不冲突） |
| POST | /api/account/{id}/delete | 删除（deleted=毫秒时间戳） |
| GET | /api/account/recycle-bin | 回收站（手写 SQL，MP 查不到已删数据） |
| POST | /api/account/{id}/restore | 恢复（先校验同名活账号，冲突拒绝） |
| POST | /api/account/demo/unique-index-pitfall | 坑①现场：错误设计删后重建 → DuplicateKeyException |
| POST | /api/account/demo/auto-filter | 坑②现场：MP 方法链 0 条 vs 手写 SQL 1 条 |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

实验路径：① 账号管理创建 `zhangsan` → 删除 → 再创建 `zhangsan`（成功，时间戳 deleted）→ ② 回收站恢复旧的——同名冲突提示（坑③）；③ 三坑演示页点两个按钮看坑①②现场。

## 六、核心场景说明

### 6.1 坑①与解法：时间戳删除法

```java
// 错误设计：uk(username)，deleted 存 0/1
// 删除 zhangsan 再重建 → DuplicateKeyException（已删行占着名字）
// 同一名字删两次后，deleted 的 0/1 两值被占完，第三次永远插不进

// 正确设计：
UNIQUE KEY uk_username_deleted (username, deleted)
@TableLogic(value = "0", delval = "UNIX_TIMESTAMP() * 1000")
private Long deleted;
```

`delval` 直接写 SQL 表达式——`removeById` 时 MP 生成 `SET deleted = UNIX_TIMESTAMP()*1000`，零样板。删 N 次有 N 个不同时间戳，唯一索引永不冲突；未删行 deleted=0 保证活数据用户名唯一。

### 6.2 坑②：自动过滤的范围

MP 方法链（selectList/selectById/update...）自动追加 `deleted=0`；**手写 @Select/@Update SQL 不追加**——恢复、回收站必须手写 SQL（否则查不到已删数据），同时手写查询想查活数据必须自己带条件，否则已删数据混入结果。演示返回三组数字：删除前手写 1 条 / 删除后 MP 方法链 0 条 / 删除后手写 1 条（坑）。

### 6.3 坑③：恢复的两难

恢复 = 把 deleted 从时间戳改回 0（只能手写 SQL）。恢复前必须校验同名活账号：冲突就**明确拒绝**（提示先处理冲突），不静默覆盖；恢复动作记审计日志。

## 七、八股速记

1. **逻辑删除不是银弹**：高价值审计/海量数据场景用归档表或物理删除+流水。
2. **唯一索引必须带 deleted**，且 deleted 存时间戳不存 0/1。
3. **@TableLogic 的 value/delval 支持 SQL 表达式**——时间戳删除法零样板。
4. **自动过滤只罩 MP 方法链**：手写 SQL 自己带条件；回收站/恢复天然要走手写。
5. **恢复三件套**：先查同名冲突、明确拒绝、留审计。
6. **逻辑删除的隐性成本**：索引膨胀、count 统计口径、联表查询忘带条件——表越大越疼。
7. **MySQL 唯一索引与 NULL**：多 NULL 不冲突是另一个解法（deleted 存 NULL/时间戳），但 MP 的 0/1 语义不兼容，时间戳法更顺。
8. **选型**：小中型业务表逻辑删除 + 时间戳法；流水/审计表归档；超热表物理删除。

详见 **docs/logical-delete-pitfalls.md**。

## 八、测试验证

```bash
mvn clean test   # 8 例：设计锁定 3（@TableLogic 注解值/schema 索引/deleted 字段类型——防回归）+ 恢复场景 3 + 自动过滤演示 1 + 密码 2（数字按实际类聚合）
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

# 逻辑删除三坑设计文档（第47章配套）

> 依据 `docs/第61篇：MyBatis-Plus逻辑删除的坑—唯一索引、查询自动过滤、恢复数据.html` 落地。

## 一、坑①：唯一索引冲突

```
错误设计：uk(username)，deleted ∈ {0, 1}
  INSERT zhangsan(deleted=0) ✓
  DELETE zhangsan → UPDATE deleted=1
  INSERT zhangsan(deleted=0) ✗ DuplicateKeyException（已删行占着 username）
  再删再建：deleted 只剩 0/1 两值，第三次永远插不进

正确设计（时间戳删除法）：uk(username, deleted)，deleted ∈ {0, 毫秒时间戳}
  INSERT zhangsan(deleted=0) ✓
  DELETE → UPDATE deleted=1727600000000
  INSERT zhangsan(deleted=0) ✓（uk 键值 (zhangsan,0) 与 (zhangsan,1727...) 不同）
  删 N 次 → N 个不同时间戳，uk 永不冲突
```

MP 零样板实现：`@TableLogic(value = "0", delval = "UNIX_TIMESTAMP() * 1000")`——removeById 自动生成 `SET deleted = UNIX_TIMESTAMP()*1000`。

## 二、坑②：查询自动过滤的范围

| 写法 | 自动加 deleted 过滤？ |
| --- | --- |
| `selectList / selectById / selectOne / update / delete`（MP 方法链） | ✓ 自动 |
| 手写 `@Select` / `@Update` / XML SQL | ✗ **不自动** |

推论：
- 回收站、恢复必须用**手写 SQL**（MP 方法链被自动过滤挡着已删数据，查不到）。
- 手写查询想查活数据**必须自己带** `deleted = 0`，否则已删数据混入——演示返回的三组数字就是这个对照。

## 三、坑③：恢复数据

```
恢复流程：
  1. 手写 SQL 从回收站取目标行（MP 方法链做不到）
  2. 校验同名活账号存在与否：
     - 存在 → 明确拒绝（提示先处理冲突：改名/删除活账号/放弃恢复）
     - 不存在 → UPDATE deleted = 0
  3. 审计日志（谁恢复了谁、原 deleted 时间戳）
```

拒绝优于静默覆盖：恢复是低频管理操作，冲突时让操作者做选择，比自动改名/覆盖安全得多。

## 四、逻辑删除的隐性成本（选型依据）

- 索引膨胀：deleted 列进所有查询条件，索引列变多。
- 统计口径：count 默认只数活数据，报表要全量必须手写。
- 联表查询：每张表都要记得带 deleted 条件（手写场景）。
- 唯一索引：必须按本文档设计。

**选型建议**：中小业务表逻辑删除 + 时间戳法；强审计/流水表归档表；超热表物理删除 + 删除流水。

## 五、生产 Checklist

- [ ] 所有 @TableLogic 表的唯一索引都带 deleted 字段
- [ ] deleted 存时间戳（非 0/1），delval 用 SQL 表达式
- [ ] 手写 SQL 审查：该带 deleted 条件的是否都带了
- [ ] 恢复接口有同名冲突校验 + 审计日志
- [ ] 回收站数据定期物理清理（归档或真删），防表膨胀

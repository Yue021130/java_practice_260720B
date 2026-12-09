# 第42章：分布式定时任务实战（分布式锁 + 动态 Cron + 故障转移）

## 一、业务背景

`@Scheduled(fixedDelay = 30000)` 写到代码里那天起，三个问题就跟着来了：改节奏要发版（硬编码 cron）、多实例部署同一任务重复执行（无互斥）、实例崩了任务停摆（无转移）。本章依据 `docs/` 原文档把三大主题一次落地：

- **分布式锁**：Redis `SET key value NX EX lease` + Lua 校验释放——多实例下同一任务只有一个实例执行；
- **动态 Cron**：任务定义（cron/启停）存 `scheduled_task` 表，调度器每次触发前重查表达式——改库即生效，不重启不发版；
- **故障转移**：持锁实例崩溃 → 租约 30s 到期 → 其他实例下个周期自然抢到锁接管。**租约 + 抢占就是完整方案，不需要心跳协议**。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + ThreadPoolTaskScheduler（Trigger 动态取 cron） |
| 分布式锁 | Redis SET NX EX + Lua 释放（`spring-boot-starter-data-redis`） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（scheduled_task / task_run_log） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7（/swagger-ui.html） |
| 前端 | Vue3 + Vite 5 + Element Plus + Pinia + Axios |

## 三、项目结构

```
42-distributed-scheduler-practice/
├── pom.xml
├── docs/（原文档 + distributed-scheduler-design.md + sql/schema.sql）
├── src/main/java/com/example/dst/
│   ├── DstApplication.java
│   ├── lock/                          # 【主角一】分布式锁
│   │   ├── DistributedLock.java       # 接口（可 mock / 可替换实现）
│   │   └── RedisDistributedLock.java  # SET NX EX + Lua 校验释放 + 有限自旋
│   ├── schedule/                      # 【主角二/三】动态调度
│   │   ├── DynamicScheduler.java      # Trigger 重查 cron + 抢锁执行模板 + 停机
│   │   └── TaskRegistry.java          # 任务名 → Runnable 注册表
│   ├── config/DemoTaskConfig.java     # 三个演示任务（同步2s/报表1s/库存50%失败）
│   └── service|controller（TaskService/TaskController/Auth）
└── web/                               # 任务列表（cron 内联编辑/启停/执行史）+ 故障转移演练
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| GET | /api/task/list | 任务列表（cron/启停/上次执行/执行次数） |
| PUT | /api/task/{name}/cron | 改 cron，**保存即生效** |
| PUT | /api/task/{name}/enabled?enabled= | 启停任务 |
| GET | /api/task/{name}/runs | 执行历史分页 |
| POST | /api/task/{name}/run-now | 立即执行（走抢锁流程） |
| POST | /api/task/{name}/simulate-crash | 故障转移演练（仅测试环境） |
| GET | /api/task/instance | 本实例标识（host@pid） |

## 五、运行方式

```bash
# 前置：MySQL 8.0 + Redis（docker run -d -p 6379:6379 redis:7）
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

验证三主题：① 改 `orderSyncTask` 的 cron 保存 → 下次触发按新节奏执行；② 开两个实例（不同端口）→ 同一时刻只有一个实例执行（另一个记 SKIPPED_BY_LOCK，执行史 instanceId 可见）；③ 点「模拟崩溃」→ 任务被锁定约 30s，租约到期后自动恢复执行。

## 六、核心场景说明

### 6.1 执行模板（DynamicScheduler.executeTask）

```
触发（Trigger 每次重查 cron 计算下次时间）
  → tryLock(lock:task:{name}, value=实例@pid:UUID, lease=30s)
  ├─ 抢到：插执行日志(started) → 跑 TaskRegistry 的 Runnable → 回写日志(finished/结果)
  │        → 回写 scheduled_task.last_run_* → finally 释放锁（Lua 校验 value）
  └─ 未抢到：记 SKIPPED_BY_LOCK（多实例下的正常竞争，不是错误）
```

### 6.2 故障转移时序

```
实例 A 持锁执行 ──崩溃──▶ 锁 key 残留，但租约 30s 后自动过期
                              │
实例 B 下个触发周期 ──tryLock──▶ SET NX 成功（A 的锁已过期）
                              ▶ 正常执行，执行日志 instanceId=B
```

没有心跳、没有选举、没有额外组件——「过期时间 + 抢占」就是转移协议。这是租约型锁相对「客户端手动管理」的核心收益。

### 6.3 优雅停机

`@PreDestroy`：取消全部 Trigger → 调度线程池 shutdown → 手动任务池排空。未主动释放的锁（如模拟崩溃的残留）靠租约到期兜底——优雅路径主动释放更快，崩溃路径租约保底，两条路都闭环。

## 七、八股速记

1. **@Scheduled 的短板**：硬编码 cron（改节奏发版）、单实例假设（多部署重复执行）、无执行治理（成败不可查）。
2. **分布式锁三要素**：互斥（SET NX 原子）、防死锁（lease 过期）、防误删（value 校验 + Lua 原子释放）。
3. **Redisson 看门狗 vs 固定租约**：看门狗自动续租适合长任务但行为黑盒；固定租约简单可预期，任务时长必须 < lease，定时任务场景够用。
4. **动态 Cron 原理**：Trigger 接口每次触发后计算下次时间——计算时重查 DB 即天然动态；非法表达式返回 null 停调，修复后 refresh 复活。
5. **故障转移 = 租约 + 抢占**：不需要心跳；心跳只是租约的一种实现。
6. **幂等**：锁内执行 + 执行日志；任务体自身也应幂等（锁只保证不并发，不保证不重复——崩溃恢复后可能重跑一次）。
7. **优雅停机三件套**：停触发、等线程、放锁（前两件主动，第三件租约兜底）。
8. **何时上框架**：任务多、要控制台、要分片广播时换 xxl-job/Quartz 集群/Elastic-Job；十几二十个任务自研这套更轻。

详见 **docs/distributed-scheduler-design.md**。

## 八、测试验证

```bash
mvn clean test   # 12 例：锁 6（抢锁/自旋/超时/释放脚本/异常兜底）+ 脚本语义 1 + 执行模板 3 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

# 实时告警设计文档（第51章配套）

> 依据 `docs/第53篇：敏感操作告警——日志异常实时推送到钉钉_企业微信，故障发现从"小时级"到"秒级".html` 落地。
> 与 40 章任务告警的分工见 README 开篇。

## 一、告警链路全图

```
业务代码 log.error("...", e)
    │
    ▼
┌─ AsyncAppender（有界队列 500，neverBlock=true）──────────────────┐
│  原则：webhook 是网络调用（毫秒~秒级），绝不能阻塞打日志线程；    │
│  队列满 → 丢告警保业务（告警可以丢，日志不能卡）。               │
└──────────────┬───────────────────────────────────────────────────┘
               ▼
ErrorLogAlertAppender
  ① Level 过滤：非 ERROR 直接 return
  ② 栈摘要截断：前 5 行 + "N more"，防长栈刷屏
  ③ ApplicationContextHolder 懒获取 AlertService（logback 早于 Spring 初始化）
               ▼
AlertService
  ① 冷却检查：fingerprint = source + title（同一 logger 的重复 ERROR 同指纹）
     1 分钟窗口内 → 丢弃（第一条已达，丢重复不丢时效）
  ② 扇出：逐个 enabled 通道 send，单通道异常被兜为失败结果
  ③ 落库 alert_record（未配 webhook 也能验证链路）
  ④ 记录时效：producedAt → 完成 的纳秒耗时
               ▼
DingTalkAlertChannel / WeComAlertChannel（markdown + @人）
```

## 二、敏感操作清单（模板）

```java
@SensitiveOp("删除订单")        // 数据删除类
@SensitiveOp("导出用户数据")    // 数据导出类（呼应 43 章导出审计）
@SensitiveOp("修改角色权限")    // 权限变更类（呼应 35 章权限中心）
@SensitiveOp("调整账户余额")    // 资损风险类
```

评审红线：新增删除/导出/权限/资金相关接口必须标注；AOP 内容（操作人/IP/参数摘要）即审计的最小集。

## 三、告警疲劳治理四件套

| 手段 | 本章落点 | 作用 |
| --- | --- | --- |
| 冷却 | AlertService 1 分钟窗口 | 刷屏压到 1 条/分钟 |
| 分级 | level 字段（ERROR/WARN） | 群可分级别路由（生产群/值班群） |
| 聚合 | 同指纹合并（冷却即最简聚合） | 100 次同错 = 1 条 |
| 静默 | 计划内变更窗口手动停通道 | 发布期间不误报 |

## 四、生产 Checklist

- [ ] AsyncAppender 有界队列 + neverBlock（两参数缺一都是隐患）
- [ ] 冷却窗口时长 ≥ 异常重试间隔（否则每次重试都报）
- [ ] webhook 走环境变量/密钥管理，不进仓库
- [ ] 告警记录 append-only，定期归档（呼应 38 章审计）
- [ ] 敏感操作清单进代码评审 checklist
- [ ] 通道健康巡检：定时造一条测试 ERROR，验证两通道可达（收发不对称即告警）
- [ ] 时效指标接入监控：p99 超过秒级说明队列积压或 webhook 抖动

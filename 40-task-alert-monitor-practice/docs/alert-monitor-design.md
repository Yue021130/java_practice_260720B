# 监控告警体系设计文档（第40章配套）

> 依据原文档（钉钉告警版）改造：通道抽象为接口，内置企微 + 邮件实现。

## 一、接口设计

```
                    ┌─────────────────────────────┐
  TaskMonitor        │  AlertService（规则+扇出）  │
  任务失败 ─────────→ │  ① 规则判定                   │ ──→ AlertChannel #1 企微（webhook markdown）
  (execute 包装)     │  ② 冷却去重（5min/任务+级别） │ ──→ AlertChannel #2 邮件（SMTP）
                    │  ③ 逐通道 send + 落库         │ ──→ AlertChannel #N ...（实现接口即可加）
                    └─────────────────────────────┘
```

**AlertChannel 契约**：

| 方法 | 语义 | 设计意图 |
| --- | --- | --- |
| channelName() | 通道标识 | 落库与前端展示 |
| isEnabled() | 是否已配置可用 | 未配置不阻塞启动、不参与发送 |
| send(AlertMessage) | 发送，返回 ChannelResult | 内部全 catch，异常=失败结果，不反噬调用方 |

**关键决策**：`send` 返回结果而不是 void——扇出层需要知道哪个通道失败了（落库 `error` 字段），运维看「告警记录」页能发现某通道长期失败（比如 SMTP 密码过期）。

## 二、规则引擎（AlertService.onTaskFailed）

| 规则 | 级别 | 说明 |
| --- | --- | --- |
| 连续失败 ≥ 3 | ERROR | 最灵敏的坏味道，不等失败率积累 |
| 执行 ≥ 5 次 且 成功率 < 50% | WARN | 样本不足不判（冷启动保护） |
| 冷却期内重复命中 | 丢弃 | key = taskName:level，窗口 5 分钟 |

冷却用 `ConcurrentHashMap<String, Long>` 存最后发送时间，简单够用；集群部署换 Redis `SETEX alert:cd:{key} 300 1`。

## 三、通道实现要点

### 3.1 企业微信（WeComAlertChannel）

- webhook：`https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx`（群设置 → 机器人 → 复制）；
- 消息体：`{msgtype:"markdown", markdown:{content:"### <font color=warning>[ERROR] 标题</font>..."}}`；
- 成功判定：响应 `errcode == 0`；
- 限制：每机器人约 20 条/分钟——冷却窗口顺带防触限。

### 3.2 邮件（EmailAlertChannel）

- `JavaMailSender` 由 spring-boot-starter-mail 自动装配，**前提是 `spring.mail.host` 有值**；没有则容器无此 Bean；
- 用 `ObjectProvider<JavaMailSender>` 懒获取 + `alert.email.to` 非空双重判定 isEnabled——测试环境不配 SMTP 应用照常启动；
- 收件人支持逗号分隔多人。

### 3.3 扩展一个新通道（以短信为例）

```java
@Component
public class SmsAlertChannel implements AlertChannel {
    @Value("${alert.sms.api-key:}") private String apiKey;

    @Override public String channelName() { return "sms"; }
    @Override public boolean isEnabled() { return !apiKey.isEmpty(); }

    @Override
    public ChannelResult send(AlertMessage message) {
        try {
            // 调用短信网关 SDK
            return ChannelResult.ok(channelName());
        } catch (Exception e) {
            return ChannelResult.fail(channelName(), e.getMessage());
        }
    }
}
```

三步完成：实现类 + 配置 + @Component。AlertService 的 List 注入自动收集，规则/冷却/落库全部复用。

## 四、生产 Checklist

- [ ] 告警通道至少两个（企微+邮件互为备份），单通道失败有记录可查
- [ ] 冷却窗口时长 ≥ 任务执行间隔 × 2（避免持续失败时漏报第二阶段）
- [ ] 通道未配置时应用必须可启动（isEnabled 判定，禁止构造器强依赖）
- [ ] 告警记录表定期归档（append-only，只插不改）
- [ ] 「手动测试告警」接口加权限（本工程已要求登录，生产加操作审计）
- [ ] 集群部署时冷却窗口换 Redis，防多实例重复告警
- [ ] 内存统计接 Micrometer 导出，与 Prometheus 体系打通

# 第40章：定时任务监控与告警实战（执行统计 + 企微/邮件告警，接口化设计）

## 一、业务背景

后台系统挂着一堆 @Scheduled 定时任务，执行失败时没人知道——直到业务方找上门。本章依据 `docs/` 原文档（定时任务监控：执行时间、成功率/失败率、钉钉告警）落地完整监控告警体系，并按需求做了两处改造：

- **告警通道钉钉 → 企业微信 + 邮件**；
- **告警抽象成接口**：`AlertChannel` 定义契约，`WeComAlertChannel` / `EmailAlertChannel` 各为独立实现，新增通道只加一个实现类（对照原文档的单通道设计，这是开闭原则的实战）。

监控侧：`TaskMonitor.execute()` 包装所有任务，统计执行次数/失败次数/平均耗时/连续失败；三个演示任务（稳定/随机失败/偶发慢）让看板立刻有数据。规则命中（连续失败 ≥3 或成功率 <50%）后经**冷却去重**扇出到全部可用通道，逐通道落 `alert_event` 表可追溯。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + @Scheduled |
| 监控 | TaskMonitor（ConcurrentHashMap + AtomicLong，无外部依赖） |
| 告警 | AlertChannel 接口 + 企微群机器人 webhook + JavaMailSender |
| 冷却 | ConcurrentHashMap 冷却窗口（同任务同级别 5 分钟一次） |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（alert_event 落库） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7（/swagger-ui.html） |
| 前端 | Vue3 + Vite 5 + Element Plus + Pinia + Axios |

## 三、项目结构

```
40-task-alert-monitor-practice/
├── pom.xml
├── docs/
│   ├── 第77篇：定时任务监控——执行时间、成功_失败率、钉钉告警.html   # 原始文档（钉钉已改造）
│   ├── alert-monitor-design.md
│   └── sql/schema.sql
├── src/main/java/com/example/tam/
│   ├── TamApplication.java
│   ├── monitor/                    # 【核心一】执行监控
│   │   ├── TaskMonitor.java        # execute() 包装：统计+异常上抛+失败回调
│   │   └── TaskStats.java          # 次数/失败/耗时/连续失败/成功率/平均耗时
│   ├── alert/                      # 【核心二】接口化告警
│   │   ├── AlertChannel.java       # 通道接口（channelName/isEnabled/send）
│   │   ├── AlertMessage.java       # 通道无关的消息模型
│   │   ├── ChannelResult.java      # 单通道结果
│   │   ├── WeComAlertChannel.java  # 企业微信群机器人（markdown webhook）
│   │   ├── EmailAlertChannel.java  # SMTP 邮件（ObjectProvider 懒装配）
│   │   └── AlertService.java       # 规则 + 冷却 + 扇出 + 落库
│   ├── job/DemoJobs.java           # 三个演示任务（稳定/随机失败/偶发慢）
│   └── controller/（Monitor/Alert/Auth）
└── web/                            # 任务监控看板 + 告警中心
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| GET | /api/monitor/tasks | 全部任务统计快照 |
| GET | /api/monitor/tasks/{name} | 单任务统计 |
| POST | /api/alert/test | 手动触发测试告警（选级别） |
| GET | /api/alert/records/page | 告警记录分页 |
| GET | /api/alert/channels | 通道状态（企微/邮件 enabled） |

## 五、运行方式

```bash
mysql -u root -p < docs/sql/schema.sql
# 告警通道配置（不配也能启动，对应通道显示未配置）：
export WECOM_WEBHOOK='https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx'
export MAIL_HOST=smtp.qq.com MAIL_USERNAME=xxx MAIL_PASSWORD=xxx ALERT_EMAIL_TO=ops@company.com
mvn spring-boot:run
cd web && npm install && npm run dev
```

验证：`dataSyncJob` 约 45 秒执行一次且随机失败 50%，连续失败 3 次后触发 ERROR 告警（企微群收到 markdown 消息/邮件收到邮件），「告警中心」页看到记录；5 分钟内规则重复命中被冷却去重。

## 六、核心场景说明

### 6.1 告警接口化（本章核心）

```java
public interface AlertChannel {
    String channelName();
    boolean isEnabled();
    ChannelResult send(AlertMessage message);
}
```

新增通道三步：① 实现接口 ② 加配置 ③ `@Component`。`AlertService` 构造器注入 `List<AlertChannel>` 自动收集全部实现，扇出逻辑零改动。原文档的钉钉通道如需保留，照 `WeComAlertChannel` 抄一个 `DingTalkAlertChannel` 即可。

### 6.2 告警规则与冷却

- 连续失败 ≥ 3 → ERROR；执行 ≥ 5 次且成功率 < 50% → WARN（样本不足不判，避免冷启动误报）；
- 冷却：同任务同级别 5 分钟只发一次——任务持续失败时不会轰炸告警群（企微机器人限制 20 条/分钟，冷却也顺手防触限）；
- 扇出隔离：单通道异常被兜底为失败结果，其他通道照常，结果逐条落 `alert_event`。

### 6.3 通道的优雅降级

两个通道都实现了「未配置即 disabled」：企微看 `alert.wecom.webhook` 是否为空；邮件用 `ObjectProvider<JavaMailSender>` 懒获取（spring.mail.host 未配置时容器里没有 MailSender Bean），没有 SMTP 或收件人即 disabled。**未配置告警不影响应用启动、不影响业务**。

## 七、八股速记

1. **监控指标**：执行次数、失败次数、成功率、平均/最近耗时、连续失败次数——连续失败比失败率更早报警（失败率要样本积累）。
2. **告警设计原则**：分级（INFO/WARN/ERROR）、冷却去重、通道抽象（OCP）、失败降级（单通道挂不影响其他）、全程留痕。
3. **企微机器人**：群设置添加机器人拿 webhook，markdown 消息体 `msgtype+markdown.content`，errcode=0 成功；约 20 条/分钟限制。
4. **邮件通道**：spring.mail.* + JavaMailSender；容器未装配时用 ObjectProvider 懒获取做条件启用。
5. **接口化收益**：新增通道零改动扇出逻辑；规则层与通道层解耦（通道不知道规则存在）。
6. **内存统计边界**：TaskMonitor 统计是单机的，集群部署要聚合需换 Redis/指标系统；与 Prometheus 的关系——本框架管「任务级业务告警」，Prometheus 管「资源级指标」。
7. **告警风暴治理**：冷却窗口、分级聚合、夜间静默策略，一个不能少。

详见 **docs/alert-monitor-design.md**（含 SmsAlertChannel 扩展示例）。

## 八、测试验证

```bash
mvn clean test   # 16 例：统计 3 + 监控器 2 + 规则/扇出/冷却 5 + 企微通道 4 + 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

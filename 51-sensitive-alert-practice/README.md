# 第51章：敏感操作与日志异常实时告警实战（钉钉/企微，发现时效从小时级到秒级）

## 一、业务背景

故障发现靠「用户报障 → 翻日志」是小时级链路。本章依据 `docs/` 原文档做**日志即告警源**：自定义 logback Appender 把 ERROR 日志秒级推送钉钉/企微，再加 `@SensitiveOp` 注解把删除/导出/权限变更等敏感操作变成实时告警——发现时效从小时级到秒级。

> 与 40 章分工：40 章 = 任务失败率告警（统计驱动，企微/邮件）；本章 = 日志异常推送（Appender 驱动，告警源是日志本身）+ **钉钉通道**（40 章没有）+ 敏感操作注解 + 时效实测。两套互补，共用接口化通道与冷却设计。

线上 API 文档（springdoc-openapi）：**http://localhost:8080/swagger-ui.html**

## 二、技术栈

| 层级 | 技术 |
| --- | --- |
| 后端 | Spring Boot 2.7.18 + Java 8 + logback 自定义 Appender + Spring AOP |
| 通道 | 企微群机器人 + **钉钉机器人**（AlertChannel 接口，双实现） |
| 可靠性 | AsyncAppender（有界队列 + neverBlock，推送不阻塞业务日志）+ 冷却限频 |
| 存储 | MyBatis-Plus 3.5.5 + MySQL 8.0（alert_record 落库） |
| 认证 | Sa-Token 1.39.0（JWT 无状态） |
| 文档 | springdoc-openapi 1.7 |
| 前端 | Vue3 + Vite 5 + Element Plus |

## 三、项目结构

```
51-sensitive-alert-practice/
├── pom.xml
├── docs/（原文档 + realtime-alert-design.md + sql/schema.sql）
├── src/main/java/com/example/sal/
│   ├── SalApplication.java
│   ├── alert/                         # 【本章核心】
│   │   ├── ErrorLogAlertAppender.java # 招牌：ERROR 日志 → 告警（级别过滤+栈摘要截断）
│   │   ├── SensitiveOp.java / SensitiveOpAspect.java   # 敏感操作注解 + AOP
│   │   ├── AlertService.java          # 扇出 + 冷却 + 落库 + 时效统计
│   │   ├── AlertChannel.java          # 接口 + WeCom/DingTalk 两实现
│   │   └── AlertMessage.java / ChannelResult.java
│   ├── config/AlertAppenderConfig.java    # Appender 挂 root（包 AsyncAppender）
│   └── controller/AlertLabController.java # 制造异常/敏感操作/时效端点
└── web/                               # 告警实验室：触发→时效实测→通道配置
```

## 四、接口清单

> 全部需 `Authorization: <token>`（admin/123456），文档见 /swagger-ui.html。

| 方法 | 接口 | 说明 |
| --- | --- | --- |
| POST | /api/lab/make-error | 制造异常：ERROR 日志秒级推送 |
| POST | /api/lab/make-errors?count= | 连发 ERROR：验证冷却限频 |
| POST | /api/lab/normal-op | 正常操作（对照：INFO 不告警） |
| DELETE | /api/lab/order/{id} | 敏感操作（@SensitiveOp 删单告警） |
| GET | /api/lab/latency | **发现时效实测**：产生→推送毫秒数 |

## 五、运行方式

```bash
# 可选：配 webhook 环境变量（不配则通道 disabled，记录仍落库）
export WECOM_WEBHOOK='https://qyapi.weixin.qq.com/...'
export DINGTALK_WEBHOOK='https://oapi.dingtalk.com/...' DINGTALK_AT_MOBILES='13800000000'
mysql -u root -p < docs/sql/schema.sql
mvn spring-boot:run
cd web && npm install && npm run dev
```

验证：① 点「制造异常」→ 群里秒收 markdown 告警（含堆栈摘要前 5 行）；② 点「连发 10 条」→ 只收 1 条（冷却限频）；③ 初始化订单后点「敏感操作：删除订单」→ 收到带操作人/IP/参数的告警。

## 六、核心场景说明

### 6.1 日志告警链路（本章招牌）

```
业务代码 log.error("...", e)
  → AsyncAppender（有界队列 500 + neverBlock：推送不阻塞业务线程，满了丢告警保业务）
    → ErrorLogAlertAppender（级别过滤 + 栈摘要截断 5 行）
      → AlertService（冷却窗口：同 logger 1 分钟 1 条，防刷屏轰炸）
        → DingTalkAlertChannel / WeComAlertChannel（扇出，单通道失败隔离）
```

Appender 挂接用程序方式（`AlertAppenderConfig`）而非 XML：Appender 需要 Spring Bean（AlertService），XML 引用 Bean 需要 evaluator 插件，程序挂接更直白；Bean 通过 `ApplicationContextHolder` 懒获取（logback 早于 Spring 初始化）。

### 6.2 敏感操作告警

`@SensitiveOp("删除订单")` 标注方法 → AOP **执行成功后**推送（失败可能是误触，成功才是既成事实），内容含操作人/IP/参数摘要。敏感操作治理从「wiki 清单」变成「机制兜底」——新增敏感操作 = 加个注解。

### 6.3 时效实测

`AlertService` 记录「日志产生 → 推送完成」纳秒耗时，`GET /api/lab/latency` 返回毫秒实测。秒级只解决**发现**，定位靠日志链路（traceId，37/50 章）、响应靠预案——时效链路三段的边界写在响应 note 里。

## 七、八股速记

1. **告警源三分法**：指标告警（Prometheus）、日志告警（本章）、事件告警（业务埋点）——覆盖问题不同侧面，互补不替代。
2. **Appender 两条铁律**：套 AsyncAppender（webhook 是网络调用，阻塞打日志线程就是事故）；推送失败绝不影响业务日志链路。
3. **冷却防轰炸**：同指纹 1 分钟 1 条，第一条即达——丢重复信息不丢时效。
4. **敏感操作治理**：注解化（机制兜底）+ 评审红线（新增敏感操作必须标注）。
5. **钉钉 vs 企微**：markdown 协议几乎一致；钉钉 @人走 at.atMobiles 顶层数组，企微写在文本里；频率限制同级。
6. **时效链路**：发现（秒级，本章）→ 定位（traceId 全链路）→ 响应（预案演练）——别指望告警解决全部。
7. **与 40 章分工**：任务失败率走 40 章（统计+趋势）；突发异常走本章（实时+现场）。
8. **告警疲劳**：冷却、分级、聚合、静默四件套，少一件值班同学就会关掉群。

详见 **docs/realtime-alert-design.md**。

## 八、测试验证

```bash
mvn clean test   # 11 例：Appender 2（级别过滤/栈截断——测试替身注入 AlertService）+ 钉钉 payload 2 + 服务 5（扇出隔离/冷却/分 logger 冷却键/落库/时效）+ 密码 2
cd web && npm install && npm run build
```

## 九、作者

Yue021130 <169446203@qq.com>

# 结构化 JSON 日志设计文档（第50章配套）

> 依据 `docs/第55篇：日志输出中的JSON格式化——ELK友好，让日志从"文本"变"数据".html` 落地。

## 一、双 encoder 取舍

| | LogstashEncoder | LoggingEventCompositeJsonEncoder（本章） |
| --- | --- | --- |
| 字段 | 全量开箱（@version/host/pid 等） | 只输出声明的字段 |
| 字段名 | 固定（log_level/logger_name…） | 完全可控（可 snake_case 规范化） |
| 定制 | 开关式配置 | providers 自由组合（MDC/arguments/nested 结构） |
| 适用 | 快速接入、无规范团队 | 有日志规范、字段治理要求的团队 |

## 二、字段配方语义

```
timestamp   时间戳（ISO8601，ES 自动识别为 date 类型）
level       级别（Kibana 左侧过滤栏的字段）
logger_name / thread_name   定位代码位置
message     人类可读摘要（kv 参数只进字段不进 message，或按格式模板并入）
trace_id/user_id   ← MDC：请求级上下文，Filter 设置、finally 清理
order_id/amount/pay_channel   ← StructuredArguments.kv：本条日志业务字段
stack_trace 异常栈单字段（内部换行转义，整行 JSON 单行输出）
```

## 三、单行 JSON 的意义

ELK 采集以**行**为单位（Filebeat 按行读、ES _id 按行生成）。多行栈若不收敛为单字段，一条日志被拆成几十行、栈的每一行都成独立事件——检索和聚合全废。`stackTrace` provider 把栈序列化为一个字符串字段，是 JSON 日志可用的前提（有真实测试锁定：输出不含换行、stack_trace 含完整栈）。

## 四、检索模拟与生产映射

| 本章实现 | 生产对应 |
| --- | --- |
| 写 logs/app.json 文件 | Filebeat 采集任何日志文件 |
| LogQueryService 按字段过滤 | ES query（term/match/range 组合） |
| 返回最后 200 行 | ES from/size 分页 |
| 前端表格 + 展开原始 JSON | Kibana Discover |

## 五、生产 Checklist

- [ ] logback 与 logstash-encoder 版本兼容（Boot 2.7/logback 1.2 → encoder 7.2，有测试锁定）
- [ ] 字段命名规范（snake_case）写进团队约定，Composite 配方里统一转换
- [ ] MDC 在 Filter 设置 + finally 清理（防线程复用串号，呼应 37 章）
- [ ] 敏感字段不进日志（呼应 37 章 %replace 脱敏）
- [ ] encoder 性能压测：超高频路径（如 RPC 帧日志）评估异步 appender
- [ ] ES 索引模板预定义字段类型（timestamp→date、amount→keyword/数值）

# 日志上下文设计文档（第54章配套）

> 依据 `docs/第48篇：统一日志上下文——自动注入用户ID、IP、请求路径，让每行日志自带"身份标签".html` 落地。

## 一、注入时序（坑的成因）

```
HTTP 请求
  → Tomcat 线程池（线程复用！）
  → LogContextFilter（@Order(LOWEST)）  ←── 必须在 Sa-Token 之后
        ├─ traceId 透传/生成
        ├─ userId = StpUtil.getLoginIdDefaultNull() ?? "anonymous"   ←── 这里才拿得到
        ├─ clientIp = X-Forwarded-For 优先
        └─ requestPath / method
  → Sa-Token 认证 Filter（已登录则 StpUtil 就绪）
  → Controller / Service / Mapper（日志全部带标签）
  ← finally：MDC.clear()（全清，防串号）
```

顺序错了的表现：userId 永远 `anonymous`——因为 Filter 在认证前执行，StpUtil 还没拿到登录态。

## 二、字段字典

| 字段 | 来源 | 语义 | 检索价值 |
| --- | --- | --- | --- |
| traceId | 请求头透传/生成 | 一次请求的全链路串联 | 按链路拉全部日志 |
| userId | Sa-Token 登录态 | 操作人身份 | 按用户拉全部操作 |
| clientIp | X-Forwarded-For / remoteAddr | 来源地址 | 按 IP 追踪异常来源 |
| requestPath | request.getRequestURI() | 请求路径 | 按接口聚合耗时/错误 |
| method | request.getMethod() | HTTP 方法 | 配合路径定位动作 |

## 三、与结构化日志的组合

MDC 字段在文本 pattern 里是列、在 JSON 日志里是字段——同一套注入逻辑双形态生效。生产接 ELK 时这些字段直接成为可过滤/聚合的字段（50 章）。

## 四、生产 Checklist

- [ ] Filter 顺序在认证之后（有测试锁定字段 + 注释）
- [ ] finally 全清 MDC（线程复用串号铁律）
- [ ] 字段命名规范（traceId/userId/clientIp/requestPath/method），与 ELK 索引模板对齐
- [ ] X-Forwarded-For 只作展示用，安全判定配合网关
- [ ] 敏感字段（密码/token）永不进 MDC
- [ ] 异步线程的 MDC 透传（TaskDecorator/TTL，37 章）

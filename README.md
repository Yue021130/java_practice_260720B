# Java 场景模拟测试

始于 2026 年 7 月 20 日。

本仓库是「java高级知识」系列的可运行场景练习集，每个专题都用 **Spring Boot 后端 + 前端面板** 把知识点包装成可交互的实验场景，
配合中文注释与 README 中的「面试八股」速记，边跑边学。

## 已完成的专题

| 目录 | 主题 | 前端 | 后端端口 | 前端端口 |
| --- | --- | --- | --- | --- |
| [01-thread-pool-practice](01-thread-pool-practice/) | Java 线程池实践：七大参数、四种拒绝策略、动态调参 | React 18 + Vite | 8081 | 5174 |
| [02-juc-practice](02-juc-practice/) | Java 并发包（JUC）全场景：锁 / 原子类 / 并发容器 / 同步工具 / CompletableFuture / ThreadLocal / JMM | Vue 3 + Vite | 8082 | 5175 |
| [03-collections-generics-practice](03-collections-generics-practice/) | Java 集合与泛型全场景：List / Set / Map / Queue / 工具类 / 泛型 / 综合实战 | Vue 3 + Vite | 8083 | 5176 |
| [04-mybatis-plus-practice](04-mybatis-plus-practice/) | Spring Boot + MyBatis-Plus 全场景：实体注解 / BaseMapper / IService / 条件构造器 / 分页 / 逻辑删除 / 乐观锁 / 批量操作 | Vue 3 + Vite | 8084 | 5177 |
| [05-threadlocal-practice](05-threadlocal-practice/) | ThreadLocal 全场景：线程隔离 / Web 上下文 / MDC / 线程池串号 / TTL 透传 / 内存泄漏 | Vue 3 + Vite | 8085 | 5178 |
| [06-stream-lambda-practice](06-stream-lambda-practice/) | Stream / Lambda / Optional 全场景：函数式接口 / Collectors / 基本类型流 / 并行流正确使用与踩坑 | Vue 3 + Vite | 8086 | 5179 |
| [07-springboot-async-practice](07-springboot-async-practice/) | Spring Boot 异步任务与线程池：@Async / ThreadPoolTaskExecutor / 拒绝策略 / 上下文透传 / 批量聚合 / 优雅关闭 | Vue 3 + Vite | 8087 | 5180 |
| [08-springboot-core-practice](08-springboot-core-practice/) | Spring Boot 核心能力实战：条件装配 / 生命周期 / 属性绑定 / 事件监听 / 启动流程 / 常用注解 | Vue 3 + Vite | 8088 | 5181 |
| [09-exception-practice](09-exception-practice/) | Java 异常体系全场景：分类 / try-catch-finally / try-with-resources / 常见异常 / Spring 全局异常 / 并发异常 / 最佳实践 | Vue 3 + Vite | 8089 | 5182 |
| [10-sa-token-practice](10-sa-token-practice/) | Sa-Token 全功能实践：登录认证 / 权限鉴权 / Session / 踢人封禁 / SSO / OAuth2.0 / Redis / JWT / API 签名 / 网关 / RPC / Quick 登录 | Vue 3 + Vite | 8090 | 5183 |
| [11-thread-pool-advanced-practice](11-thread-pool-advanced-practice/) | Java 线程池深度实践：源码流程 / 七大参数 / 7 种阻塞队列 / 4 种拒绝策略 / Executors 工厂风险 / 生命周期 | Vue 3 + Vite | 8091 | 5184 |
| [12-springboot-mail-practice](12-springboot-mail-practice/) | Spring Boot 邮件服务实践：基础文本 / 富文本 HTML / 附件 / 内联图片 / Thymeleaf 模板 / 异步发送 / 失败重试 / Quartz 定时任务 / @EventListener 事件监听 / 编码与邮件头 / 常见坑 | Vue 3 + Vite | 8092 | 5185 |
| [13-unsafe-practice](13-unsafe-practice/) | 魔法类 Unsafe 实践：获取实例 / 堆外内存 / 绕过构造器 / CAS 原子操作 / 字段偏移与对象布局 / park-unpark / 内存屏障 / 危险与本质 | Vue 3 + Vite | 8093 | 5186 |
| [14-springboot-excel-practice](14-springboot-excel-practice/) | Spring Boot + EasyExcel 导入导出实践：注解映射 / 样式 / 复杂表头 / 大数据量导出 / 数据校验与错误回写 / 监听器增量读取 / 模板填充 / Web 下载与上传 / 常见坑与调优 | Vue 3 + Vite | 8094 | 5187 |
| [15-caffeine-practice](15-caffeine-practice/) | Spring Boot + Caffeine 缓存实践：快速开始 / 淘汰策略 / 刷新与异步 / 统计监控 / **缓存预热** / 穿透击穿雪崩与单飞 / 两级缓存 / Spring Cache 注解 / 缓存一致性 / 常见坑与调优 | Vue 3 + Vite | 8095 | 5188 |
| [16-thread-communication-practice](16-thread-communication-practice/) | Java 线程间通信方式实践：共享内存(volatile/原子类) / 等待通知(wait-notify/Condition) / 线程协作(join/interrupt/LockSupport) / JUC 同步工具 / 阻塞队列 / 异步结果传递 / 管道通道 / 选型总结 | Vue 3 + Vite | 8096 | 5189 |
| [17-api-signature-practice](17-api-signature-practice/) | 基于 appid + appkey 的 HMAC-SHA256 接口签名鉴权实践：核心原理 / 签名计算 / 服务端验签 / 防重放(时间戳+nonce) / 请求体完整性 / 规范化 / 简化版 / 拦截器实战 / 选型对比 | Vue 3 + Vite | 8097 | 5190 |
| [18-optional-stream-practice](18-optional-stream-practice/) | Java Optional + Stream 真实业务场景实践：用户画像聚合 / 订单报表统计 / 菜单权限树 / 批量数据清洗 / SKU 最优价格 / 消息通知过滤 / Excel 导入校验 / 分页再加工 / 反模式对比 | Vue 3 + Vite | 8098 | 5191 |
| [19-unified-response-practice](19-unified-response-practice/) | Spring Boot 统一返回结果封装实战：Result / ResultCode / ResultFactory / PageResult / ResponseBodyAdvice 全局自动包装 / 全局异常处理 / 前端 axios 拦截器 / Swagger 显示统一包装结构 / String 返回值两种稳妥方案 | Vue 3 + Vite | 8099 | 5192 |
| [20-custom-annotation-aop-practice](20-custom-annotation-aop-practice/) | Spring Boot 自定义注解 + AOP 高阶玩法实战：内置注解 / 元注解 / 自定义注解 + AOP / 操作日志 / 权限校验 / 接口限流 / 数据脱敏 / 耗时监控 / @Repeatable / Bean Validation / 注解组合 | Vue 3 + Vite | 8100 | 5193 |
| [21-nio2-file-practice](21-nio2-file-practice/) | Java NIO.2 文件操作实战：Path / Files / WatchService / 文件遍历 / 属性读写 / 拷贝移动删除 / 异步文件通道 | Vue 3 + Vite | 8101 | 5194 |
| [22-easyexcel-stream-practice](22-easyexcel-stream-practice/) | EasyExcel 流式导出实战：大数据量分页 / 临时文件 / 任务状态 / 内存优化 / Web 下载 / 异步生成 | Vue 3 + Vite | 8102 | 5195 |
| [23-easy-excel-practice](23-easy-excel-practice/) | Easypoi + EasyExcel 导入导出实战：注解映射 / 自定义 Converter / 组内重复校验 / 错误回写 / Web 上传下载 | Vue 3 + Vite | 8103 | 5196 |
| [24-async-event-practice](24-async-event-practice/) | 异步任务与事件解耦实战：@Async 自定义线程池 / ApplicationEventPublisher / 多监听器并行 / 同步 vs 异步对比 | Vue 3 + Vite | 8104 | 5197 |
| [25-bigdecimal-practice](25-bigdecimal-practice/) | BigDecimal 高精度金额计算实战：四则运算与除法精度 / compareTo 比较 / 分账尾差 / 科学计数法坑 / 格式化与取舍 | Vue 3 + Vite | 8105 | 5198 |
| [26-tree-strategy-practice](26-tree-strategy-practice/) | 树形结构与策略模式实战：扁平结构转嵌套 children / 部门树菜单树 / 策略模式消除 if-else | Vue 3 + Element Plus | 8080 | 5173 |
| [27-transaction-ip-practice](27-transaction-ip-practice/) | 事务失效与 IP 归属地实战：@Transactional 失效 5 场景 / 传播行为 / H2 内存库演示 / IP 解析 | Vue 3 + Element Plus | 8080 | 5173 |
| [28-rbac-permission-practice](28-rbac-permission-practice/) | RBAC 权限 + 动态路由 + 数据权限实战：用户角色权限 / Sa-Token 鉴权 / 前端动态菜单 / 行级数据权限 | Vue 3 + Element Plus | 8080 | 5173 |
| [29-caffeine-cache-practice](29-caffeine-cache-practice/) | 前后端分离 + Caffeine 缓存实战：Sa-Token JWT 无状态登录 / @Cacheable 注解 / 命中率统计 / 增删改清缓存 | Vue 3 + Element Plus | 8080 | 5173 |
| [30-validation-masking-practice](30-validation-masking-practice/) | 参数校验 + 数据脱敏实战：JSR-303 分组校验 / 自定义 @Phone @IdCard 注解 / Jackson @Sensitive 序列化打码 / 全局异常 | Vue 3 + Element Plus | 8080 | 5173 |
| [31-resource-audit-practice](31-resource-audit-practice/) | 资源管理与审计日志实战：可重复读取 RequestWrapper / 审计日志拦截器 / 资源 CRUD | Vue 3 + Element Plus | 8080 | 5173 |
| [32-servlet-filter-practice](32-servlet-filter-practice/) | Servlet 过滤器链实战：TraceId / 编码 / XSS 清洗 / Timing 过滤器 / Sa 鉴权过滤器 | Vue 3 + Element Plus | 8080 | 5173 |
| [33-spring-cache-practice](33-spring-cache-practice/) | Spring Cache 二级缓存实战：Caffeine(L1) + Redis(L2) 自定义二级缓存 / @Cacheable 注解 / 穿透击穿雪崩防护 / 命中率监控 | Vue 3 + Element Plus | 8080 | 5173 |
| [34-spring-event-practice](34-spring-event-practice/) | Spring Event 事件监听实战：同步/异步监听 / @TransactionalEventListener(AFTER_COMMIT) / @Order 顺序 / condition SpEL / 本地消息表可靠性 | Vue 3 + Element Plus | 8080 | 5173 |
| [35-permission-design-practice](35-permission-design-practice/) | 企业级权限中心实战：RBAC 五表 / 动态路由菜单 / 规则化五级数据权限 / 越权防护(IDOR) / 操作审计与登录日志 | Vue 3 + Element Plus | 8080 | 5173 |
| [37-traceable-logging-practice](37-traceable-logging-practice/) | 日志优雅可追溯实战：traceId 全链路穿透（@Async/CompletableFuture/定时任务/模拟MQ） / Logback 分时分天切割 / 级别分文件 / 落盘脱敏 / 线程池进度可视化 | Vue 3 + Element Plus | 8080 | 5173 |
| [38-production-hardening-practice](38-production-hardening-practice/) | 生产级 Spring Boot 加固实战：Spring Security + JWT + 令牌黑名单 / Bucket4j 限流 / CORS 白名单 / JSON 日志与 traceId / Actuator + Prometheus / Testcontainers / 审计落库与备份 | Vue 3 + Element Plus | 8080 | 5173 |
| [39-delay-queue-practice](39-delay-queue-practice/) | 生产级延迟队列实战：Redis ZSET + Lua 原子抢单 / @Scheduled 消费 / 库表补偿扫描 / 优雅停机与在途排空 / 状态机幂等 | Vue 3 + Element Plus | 8080 | 5173 |
| [40-task-alert-monitor-practice](40-task-alert-monitor-practice/) | 定时任务监控与告警实战：执行次数与耗时统计 / 成功率与连续失败判定 / 告警通道接口化（企微 + 邮件） / 冷却去重 / 告警落库追溯 | Vue 3 + Element Plus | 8080 | 5173 |
| [41-websocket-progress-practice](41-websocket-progress-practice/) | 批量任务进度 WebSocket 推送实战：STOMP 主题广播 / 握手令牌鉴权 / 进度快照补偿 / 停机广播与任务排空 / 实时进度条 | Vue 3 + Element Plus | 8080 | 5173 |
| [42-distributed-scheduler-practice](42-distributed-scheduler-practice/) | 分布式定时任务实战：Redis 租约锁 / 动态 Cron 改库即生效 / 持锁执行 / 租约到期故障转移 / 任务运行日志 | Vue 3 + Element Plus | 8080 | 5173 |
| [43-streaming-export-practice](43-streaming-export-practice/) | 千万级数据导出优化实战：全量加载与分页与游标流式三方式对照 / MyBatis Cursor / CSV 流式写出 / 内存峰值观测 | Vue 3 + Element Plus | 8080 | 5173 |
| [44-event-transaction-practice](44-event-transaction-practice/) | Spring 事件异步化与事务边界实战：六组合监听器行为矩阵 / 同步监听异常回滚陷阱 / @Async 异常兜底 / @TransactionalEventListener | Vue 3 + Element Plus | 8080 | 5173 |
| [45-optimistic-pessimistic-lock-practice](45-optimistic-pessimistic-lock-practice/) | 乐观锁 vs 悲观锁实战：无锁丢失更新实证 / MyBatis-Plus @Version 限次退避重试 / SELECT FOR UPDATE 行锁 / ABA 问题剖析 | Vue 3 + Element Plus | 8080 | 5173 |
| [46-batch-push-practice](46-batch-push-practice/) | 批量消息推送优化实战：主键范围分片 / 有界线程池背压 / 逐片加载内存控制 / 零依赖限速器 / 推送记录批量落库 | Vue 3 + Element Plus | 8080 | 5173 |
| [47-logical-delete-practice](47-logical-delete-practice/) | MyBatis-Plus 逻辑删除避坑实战：唯一索引冲突 / 手写 SQL 绕过自动过滤 / 回收站恢复 / 时间戳删除法正反对照 | Vue 3 + Element Plus | 8080 | 5173 |
| [48-two-level-cache-practice](48-two-level-cache-practice/) | Redis + Caffeine 二级缓存生产版：淘汰驱动热冷分层 / pub/sub 失效广播 / 热度 TopN 预热 / 命中率与广播统计监控 | Vue 3 + Element Plus | 8080 | 5173 |
| [49-batch-insert-practice](49-batch-insert-practice/) | 批量插入与更新最佳实践实战：循环逐条与 foreach 与 JDBC batchUpdate 三方式对比 / rewriteBatchedStatements 参数 / 分批提交切分 | Vue 3 + Element Plus | 8080 | 5173 |
| [50-json-logging-practice](50-json-logging-practice/) | 结构化 JSON 日志实战：LoggingEventCompositeJsonEncoder 字段级配方 / StructuredArguments 业务字段 / MDC 与异常栈输出 / 模拟 ELK 按字段检索 | Vue 3 + Element Plus | 8080 | 5173 |
| [51-sensitive-alert-practice](51-sensitive-alert-practice/) | 敏感操作与日志异常实时告警实战：自定义 Logback Appender 推送 ERROR 日志 / 钉钉与企微双通道 / @SensitiveOp 切面 / 冷却限频 / 告警落库 | Vue 3 + Element Plus | 8080 | 5173 |
| [52-chunk-upload-practice](52-chunk-upload-practice/) | 大文件分片上传与断点续传实战：分片 init/chunk/complete 协议 / 秒传去重 / 幂等分片上传 / NIO FileChannel 合并与 SHA-256 校验 / 前端增量 SHA-256 并发分片 | Vue 3 + Element Plus | 8080 | 5173 |
| [53-async-orchestration-practice](53-async-orchestration-practice/) | 异步任务编排实战：CompletableFuture 并行编排 / 关键与非关键任务分级 / Saga 逆序补偿 / 超时控制 / 下单发券积分通知案例 | Vue 3 + Element Plus | 8080 | 5173 |
| [54-log-context-practice](54-log-context-practice/) | 统一日志上下文实战：MDC 五字段身份标签（traceId/用户ID/IP/请求路径/方法） / 认证后注入时机控制 / 线程池透传 / 出口清理防串号 | Vue 3 + Element Plus | 8080 | 5173 |
| [55-async-logging-practice](55-async-logging-practice/) | 日志异步写入优化实战：AsyncAppender 有界队列与 neverBlock / 同步与异步双 Profile 对比 / 压测耗时实测 / 队列参数语义 | Vue 3 + Element Plus | 8080 | 5173 |

> 第 26 章起部分项目升级为全家桶栈：Sa-Token JWT 无状态登录 + Knife4j 文档 + Element Plus + Pinia + Axios 拦截器（见各项目 README）。

## 通用启动方式

进入对应子目录后：

```bash
# 后端
mvn spring-boot:run

# 前端（另开终端）
cd web
npm install
npm run dev
```

然后按上表端口打开浏览器即可。

## 统一技术栈

- 后端：Spring Boot 2.7.18 + Java 8 + Maven + Lombok + springdoc-openapi 1.7.0
- 前端：Vite 5 + axios + 纯手写 CSS（无 UI 库）
- 测试：JUnit 5 + MockMvc + AssertJ

每个子目录都有独立的 `README.md`，详细说明该专题的场景清单、面试要点、接口文档与实验顺序。

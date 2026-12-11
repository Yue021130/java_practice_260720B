# 事件异常 × 事务边界矩阵设计文档（第44章配套）

> 依据 `docs/第71篇：Spring事件机制异步化—@Async ＋ 自定义事件 ＋ 事务边界（监听器异常导致回滚的坑）.html` 落地。
> 34 章讲了事务事件的基础与 AFTER_COMMIT 防坑，本文档聚焦**异常处理矩阵**与异步工程细节，不重复 34 章内容。

## 一、矩阵设计

同一事件 `OrderCreatedEvent(mode, orderId, orderNo)` 由 6 个监听器按 `condition = "#event.mode == '...'"` 路由消费。每个监听器**先插消费记录、再按剧本行动**——记录就是「执行过」的物证：

```
            无异常剧本                抛异常剧本
同步        AFTER_COMMIT(安全)       SYNC_THROW(无事务) / TX_SYNC_THROW(事务,主角坑)
事务同步    AFTER_COMMIT              BEFORE_COMMIT_THROW(第二坑)
异步        ASYNC_AFTER_COMMIT        ASYNC(异常被吞)
```

实验服务两条发布路径：`createWithTx`（@Transactional，5 个组合走这里）与 `createWithoutTx`（NOT_SUPPORTED，SYNC_THROW 专用——无事务才能演示「异常传播但无回滚」）。

## 二、两个坑的机理

### 坑一：同步监听器在事务内抛异常 → 主事务回滚

```
@Transactional create() {
    orderMapper.insert(order);          // ① 插入订单
    publisher.publishEvent(event);      // ② 同步调用监听器（同一个线程、同一个事务）
    // 监听器: record(); throw ex;       // ③ record 同事务插入；throw → tx 标记 rollback-only
}                                       // ④ 方法结束提交 → 发现 rollback-only → 整体回滚
// 结果：订单没了，监听器自己的记录也没了
```

关键点：事件机制默认是**进程内方法调用**，不是消息投递——发布者与被调监听器共享调用栈与事务。把「发事件」当「发消息」是坑的认知根源。

### 坑二：BEFORE_COMMIT 抛异常 → 回滚

`BEFORE_COMMIT` 仍在事务提交之前，异常同样使事务回滚。只有 `AFTER_COMMIT / AFTER_ROLLBACK / AFTER_COMPLETION` 三个阶段是「主事务已定稿」的安全区。

## 三、异步异常的唯一出口

void 返回的 `@Async` 方法：调用方拿到的是「已提交线程池」的未来，异常发生时调用方代码早已返回——异常无法沿调用栈传播，Spring 把它转交 `AsyncUncaughtExceptionHandler`：

```java
@Bean
public AsyncConfigurer asyncConfigurer() {
    return new AsyncConfigurer() {
        @Override public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
            return (ex, method, params) -> log.error("异步异常唯一出口", ex);
        }
    };
}
```

**不配这个 Handler，异步异常无声消失**——生产排查「事件没生效」时第一个要查的就是日志里有没有这个出口的 ERROR。

## 四、选型决策表

| 场景 | 组合 | 理由 |
| --- | --- | --- |
| 通知/消息推送 | AFTER_COMMIT + @Async | 事务安全 + 非阻塞（34/44 章共同结论） |
| 提交前最终校验 | BEFORE_COMMIT（同步） | 校验失败就该回滚——这是特性不是坑 |
| 同步审计日志 | @EventListener + 监听器内 try-catch | 审计不能搞挂主流程 |
| 资源清理 | AFTER_COMPLETION | 提交或回滚都要执行 |
| 失败告警 | AFTER_ROLLBACK | 只在回滚时发 |

## 五、生产 Checklist

- [ ] 所有 @EventListener 评估异常影响面：事务内会回滚主流程的，加 try-catch 或改 AFTER_COMMIT
- [ ] 全局 AsyncUncaughtExceptionHandler 必配，且接告警（呼应 40 章）
- [ ] @TransactionalEventListener 的发布方方法必须有事务（fallbackExecution 默认 false，无事务事件静默丢失）
- [ ] 异步链路留痕：消费记录/日志可排查（呼应 34 章本地消息表）
- [ ] 事件线程池隔离 + 有界队列 + 拒绝策略（防监听器堆积拖垮业务）

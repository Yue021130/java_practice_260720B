# 异步任务编排设计文档（第53章配套）

> 依据 `docs/第09篇：异步任务编排实战——串行、并行、超时、异常回滚.html` 落地。

## 一、编排时序（三条路径）

```
成功路径：
  下单(INSERT CREATED)
    → 并行：coupon ✓ / points ✓ / notify ✓
    → allOf 完成
    → UPDATE status=CONFIRMED

关键失败路径（券失败）：
  下单(INSERT CREATED)
    → 并行：coupon ✗ / points ✓ / notify ✓
    → allOf 完成，有 critical 失败
    → 补偿逆序：points-undo（coupon 失败不需撤）
    → UPDATE status=FAILED_ROLLED_BACK

超时路径（通知慢）：
  下单(INSERT CREATED)
    → 并行：coupon ✓ / points ✓ / notify ⏳(2s)
    → orTimeout(500ms)：notify TIMEOUT（任务可能还在跑！）
    → 无 critical 失败 → CONFIRMED；notify 完成后补偿无需执行
```

## 二、补偿状态机与幂等

```
成功任务 → 关键失败发生 → 逆序补偿（后发成功的先撤）
补偿动作（撤券/撤积分/撤订单）必须幂等可重放：
  撤两次订单 = 撤一次订单（状态机条件 update 或唯一标记）
超时场景下补偿可能早于任务完成发出——可重放性是最后防线。
```

## 三、orTimeout 的边界（最常被误解的点）

`orTimeout(t)` 只让 CompletableFuture 在 t 后失败，**任务线程仍在跑**——CompletableFuture 没有任务中断协议。真实取消要任务体响应中断：`if (Thread.currentThread().isInterrupted()) return;`。超时后任务若随后成功，产生了「补偿已发 + 任务又成功」的中间态——所以补偿必须幂等可重放。

## 四、生产 Checklist

- [ ] 编排线程池与业务线程池隔离
- [ ] 关键性分级写进任务定义（critical 清单进代码评审）
- [ ] 补偿动作幂等（条件 update / 唯一标记）
- [ ] 编排记录落库（各任务耗时/失败原因/补偿日志）——排障与回放的事实源
- [ ] 超时阈值按下游 P99 配置（不是拍脑袋）
- [ ] 步骤 ≤5 且固定 → 手写编排；更多/审批流/可视化 → Temporal/Conductor

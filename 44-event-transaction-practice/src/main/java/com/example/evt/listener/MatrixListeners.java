package com.example.evt.listener;

import com.example.evt.entity.EventRecord;
import com.example.evt.event.MatrixModes;
import com.example.evt.event.OrderCreatedEvent;
import com.example.evt.mapper.EventRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;

/**
 * 异常 × 事务 6 组合矩阵的监听器集。
 *
 * <p>同一事件按 mode 路由（condition SpEL），每组合同一类监听器注解，
 * 先落消费记录、再按剧本抛异常——记录与异常的行为对照就是矩阵内容：</p>
 *
 * <ol>
 *   <li>SYNC_THROW：无事务，异常传播给发布方；</li>
 *   <li>TX_SYNC_THROW【主角坑】：同步监听器在发布方事务里抛异常
 *   → 事务标记 rollback-only → 订单与监听器自己的记录一起回滚；</li>
 *   <li>AFTER_COMMIT：提交后执行，异常影响不到主事务；</li>
 *   <li>ASYNC：异步执行，异常被 AsyncUncaughtExceptionHandler 吞掉；</li>
 *   <li>ASYNC_AFTER_COMMIT：提交后异步，双重保险；</li>
 *   <li>BEFORE_COMMIT_THROW【第二坑】：提交前抛异常同样回滚主事务。</li>
 * </ol>
 */
@Slf4j
@Component
public class MatrixListeners {

    private final EventRecordMapper eventRecordMapper;

    public MatrixListeners(EventRecordMapper eventRecordMapper) {
        this.eventRecordMapper = eventRecordMapper;
    }

    private void record(OrderCreatedEvent event, String listenerName, String message) {
        EventRecord record = new EventRecord();
        record.setMode(event.getMode());
        record.setListenerName(listenerName);
        record.setOrderNo(event.getOrderNo());
        record.setMessage(message);
        record.setCreateTime(LocalDateTime.now());
        eventRecordMapper.insert(record);
    }

    /** ① 同步 + 无事务：异常直接抛给发布方 */
    @org.springframework.context.event.EventListener(condition = "#event.mode == '" + MatrixModes.SYNC_THROW + "'")
    public void onSyncThrow(OrderCreatedEvent event) {
        record(event, "syncThrow", "同步监听器已执行（无事务）");
        throw new IllegalStateException("同步监听器异常（无事务场景）");
    }

    /** ②【主角坑】同步监听器在发布方事务内抛异常 → 主事务回滚 */
    @org.springframework.context.event.EventListener(condition = "#event.mode == '" + MatrixModes.TX_SYNC_THROW + "'")
    public void onTxSyncThrow(OrderCreatedEvent event) {
        record(event, "txSyncThrow", "同步监听器已执行（在发布方事务内）");
        throw new IllegalStateException("同步监听器异常：事务被标记 rollback-only");
    }

    /** ③ 事务提交后执行：异常影响不到已提交的主事务 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT,
            condition = "#event.mode == '" + MatrixModes.AFTER_COMMIT + "'")
    public void onAfterCommit(OrderCreatedEvent event) {
        record(event, "afterCommit", "AFTER_COMMIT 监听器已执行（提交后）");
    }

    /** ④ 异步：立即返回，异常被 AsyncUncaughtExceptionHandler 吞掉 */
    @Async("eventExecutor")
    @org.springframework.context.event.EventListener(condition = "#event.mode == '" + MatrixModes.ASYNC + "'")
    public void onAsync(OrderCreatedEvent event) {
        record(event, "async", "异步监听器已执行");
        throw new IllegalStateException("异步监听器异常：被 AsyncUncaughtExceptionHandler 吞掉");
    }

    /** ⑤ 提交后 + 异步：双重保险 */
    @Async("eventExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT,
            condition = "#event.mode == '" + MatrixModes.ASYNC_AFTER_COMMIT + "'")
    public void onAsyncAfterCommit(OrderCreatedEvent event) {
        record(event, "asyncAfterCommit", "提交后异步监听器已执行");
    }

    /** ⑥【第二坑】BEFORE_COMMIT 抛异常：提交前校验失败 → 主事务回滚 */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT,
            condition = "#event.mode == '" + MatrixModes.BEFORE_COMMIT_THROW + "'")
    public void onBeforeCommitThrow(OrderCreatedEvent event) {
        record(event, "beforeCommitThrow", "BEFORE_COMMIT 监听器已执行（提交前校验）");
        throw new IllegalStateException("BEFORE_COMMIT 校验失败：事务回滚");
    }
}

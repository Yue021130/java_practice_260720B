package com.example.evt.event;

/**
 * 异常 × 事务 6 组合矩阵的模式常量。
 * 每个常量对应一个监听器（MatrixListeners 中按 condition 匹配）。
 */
public final class MatrixModes {

    /** 同步监听器 + 无事务：异常直接传播给发布方（HTTP 500），无回滚可言 */
    public static final String SYNC_THROW = "SYNC_THROW";
    /** 【主角坑】同步监听器在发布方事务内抛异常：主事务回滚，订单插入被撤销 */
    public static final String TX_SYNC_THROW = "TX_SYNC_THROW";
    /** 事务提交后执行：异常不影响主事务（34 章方案） */
    public static final String AFTER_COMMIT = "AFTER_COMMIT";
    /** 异步监听器：立即返回，异常被 AsyncUncaughtExceptionHandler 吞掉 */
    public static final String ASYNC = "ASYNC";
    /** 提交后 + 异步：双重保险 */
    public static final String ASYNC_AFTER_COMMIT = "ASYNC_AFTER_COMMIT";
    /** 【第二个坑】BEFORE_COMMIT 监听器抛异常：同样导致主事务回滚 */
    public static final String BEFORE_COMMIT_THROW = "BEFORE_COMMIT_THROW";

    private MatrixModes() {
    }
}

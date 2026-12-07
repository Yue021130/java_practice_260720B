package com.example.bwp.progress;

/**
 * 批次阶段常量。
 */
public final class BatchStage {

    /** 校验阶段：数据合法性校验 */
    public static final String VALIDATING = "VALIDATING";
    /** 处理阶段：逐条执行业务 */
    public static final String PROCESSING = "PROCESSING";
    /** 完成 */
    public static final String DONE = "DONE";

    private BatchStage() {
    }
}

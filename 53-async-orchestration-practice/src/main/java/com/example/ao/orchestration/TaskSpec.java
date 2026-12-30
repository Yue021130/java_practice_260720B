package com.example.ao.orchestration;

import lombok.Builder;
import lombok.Value;

/**
 * 任务定义：名称 + 关键性 + 超时 + 补偿动作（补偿在引擎注册，本类纯描述）。
 *
 * <p>关键性分级是编排的核心决策：critical 失败必须回滚已完成的兄弟任务
 * （Saga 补偿），nonCritical 失败只记日志告警——「发通知失败不撤单」。</p>
 */
@Value
@Builder
public class TaskSpec {

    /** 任务名（对应补偿注册表） */
    String name;
    /** true=失败触发补偿回滚；false=失败只告警 */
    boolean critical;
    /** 单任务超时（毫秒）；0 表示不限 */
    long timeoutMs;
    /** 演示注入：制造失败（true 时任务体抛异常） */
    boolean injectFailure;
    /** 演示注入：额外耗时毫秒（配合 timeoutMs 演示超时） */
    long injectDelayMs;
}

package com.example.dst.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务定义：任务名唯一，cron 表达式与启停状态存库——动态 Cron 的元数据。
 */
@Data
@TableName("scheduled_task")
public class ScheduledTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务名（唯一，对应 TaskRegistry 注册的 Runnable） */
    private String taskName;

    /** cron 表达式（每次触发前重查，改库即生效） */
    private String cronExpression;

    /** 1 启用 / 0 停用 */
    private Integer enabled;

    private String description;

    private LocalDateTime lastRunAt;

    /** SUCCESS / FAILED / SKIPPED_BY_LOCK */
    private String lastRunResult;

    private String lastRunInstance;

    private LocalDateTime createTime;
}

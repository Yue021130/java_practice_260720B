package com.example.dst.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务执行日志：每次执行（含被锁跳过）落一条，故障转移排查与成功率统计的事实源。
 */
@Data
@TableName("task_run_log")
public class TaskRunLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String taskName;

    /** 执行实例标识（host@pid） */
    private String instanceId;

    private LocalDateTime startedAt;

    private LocalDateTime finishedAt;

    /** 1 成功 / 0 失败（执行中的占位也是 0） */
    private Integer success;

    private String message;

    private LocalDateTime createTime;
}

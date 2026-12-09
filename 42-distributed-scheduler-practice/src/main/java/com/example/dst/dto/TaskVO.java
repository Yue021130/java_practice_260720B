package com.example.dst.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 任务定义出参：库字段 + 累计执行次数。
 */
@Data
public class TaskVO {

    private String taskName;
    private String cronExpression;
    private Integer enabled;
    private String description;
    private LocalDateTime lastRunAt;
    private String lastRunResult;
    private String lastRunInstance;
    /** 累计执行次数（task_run_log count） */
    private Long runCount;
}

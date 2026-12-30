package com.example.ao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 编排结果记录：三任务各自状态/耗时/失败原因 + 整体结论 + 补偿日志。
 * 排障与回放的事实验。
 */
@Data
@TableName("orchestration_record")
public class OrchestrationRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private String orderNo;

    /** CONFIRMED / ROLLED_BACK */
    private String verdict;

    /** JSON：各任务结果 [{name,status,costMs,error,startedAt}] */
    private String resultsJson;

    /** JSON：补偿动作日志 */
    private String compensationJson;

    private LocalDateTime createTime;
}

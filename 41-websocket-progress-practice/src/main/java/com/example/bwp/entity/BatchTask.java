package com.example.bwp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 批量任务实体，对应表 batch_task。
 *
 * <p>进度统计由 BatchTaskEngine 在内存中驱动并经 WebSocket 实时推送，
 * 本表在提交时落一条 RUNNING 记录、批次结束时由事件监听回写最终统计，
 * 是批量任务的"最终事实"存储。</p>
 */
@Data
@TableName("batch_task")
public class BatchTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务类型，如 IMPORT_ORDER / IMPORT_USER */
    private String batchType;

    /** 状态：RUNNING 进行中，DONE 已完成 */
    private String status;

    /** 总条数 */
    private Integer total;

    /** 成功条数 */
    private Integer success;

    /** 失败条数 */
    private Integer failed;

    /** 提交人用户名 */
    private String username;

    private LocalDateTime createTime;

    /** 完成时间，进行中为 null */
    private LocalDateTime finishTime;
}

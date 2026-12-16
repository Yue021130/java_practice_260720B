package com.example.bps.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 推送结果记录（哪个用户收到哪条消息）。
 */
@Data
@TableName("push_record")
public class PushRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String taskId;

    private Long userId;

    private String title;

    /** 1 成功 / 0 失败 */
    private Integer success;

    private String message;

    private LocalDateTime createTime;
}

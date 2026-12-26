package com.example.sal.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 告警记录。
 */
@Data
@TableName("alert_record")
public class AlertRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** LOG_ERROR / SENSITIVE_OP */
    private String source;

    private String channel;

    private String title;

    private String content;

    private Integer success;

    private String error;

    private LocalDateTime createTime;
}

package com.example.tam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 告警发送记录实体，对应表 alert_event。
 *
 * <p>八股：为什么告警要落库？—— 消息通道（企微/邮件）本身不保留发送历史，
 * 落库后才能做发送审计、失败重放与统计报表，也是告警风暴时排查的依据。</p>
 */
@Data
@TableName("alert_event")
public class AlertRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 触发告警的任务名（手动测试时为 manual-test） */
    private String taskName;

    /** 发送通道（企微 / 邮件等，对应 AlertChannel.channelName()） */
    private String channel;

    /** 告警标题 */
    private String title;

    /** 告警内容 */
    private String content;

    /** 告警级别：INFO / WARN / ERROR */
    private String level;

    /** 是否发送成功：1 成功，0 失败 */
    private Integer success;

    /** 失败原因（成功时为 null） */
    private String error;

    private LocalDateTime createTime;
}

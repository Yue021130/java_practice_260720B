package com.example.tam.alert;

import lombok.Value;

import java.time.LocalDateTime;

/**
 * 告警消息：通道无关的通用模型。
 * 新增通道时只关心如何渲染这 5 个字段。
 */
@Value
public class AlertMessage {

    /** 触发任务名（手动测试时为 manual-test） */
    String taskName;
    /** 标题 */
    String title;
    /** 正文（可含多行 markdown） */
    String content;
    /** INFO / WARN / ERROR */
    String level;
    LocalDateTime timestamp;

    public static AlertMessage of(String taskName, String title, String content, String level) {
        return new AlertMessage(taskName, title, content, level, LocalDateTime.now());
    }
}

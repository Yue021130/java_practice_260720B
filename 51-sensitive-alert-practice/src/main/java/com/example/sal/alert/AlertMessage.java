package com.example.sal.alert;

import lombok.Value;

import java.time.LocalDateTime;

/**
 * 告警消息：通道无关模型。source 区分告警源（LOG_ERROR / SENSITIVE_OP）。
 */
@Value
public class AlertMessage {

    String source;
    String title;
    String content;
    String level;
    LocalDateTime timestamp;

    public static AlertMessage logError(String logger, String message, String stackSummary) {
        return new AlertMessage("LOG_ERROR",
                "【ERROR】" + logger,
                "message: " + message + "\n" + stackSummary,
                "ERROR", LocalDateTime.now());
    }

    public static AlertMessage sensitiveOp(String op, String operator, String detail) {
        return new AlertMessage("SENSITIVE_OP",
                "【敏感操作】" + op,
                "操作人: " + operator + "\n" + detail,
                "WARN", LocalDateTime.now());
    }
}

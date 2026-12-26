package com.example.sal.alert;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import ch.qos.logback.core.AppenderBase;
import com.example.sal.config.ApplicationContextHolder;
import lombok.extern.slf4j.Slf4j;

/**
 * 【本章招牌】ERROR 日志实时告警 Appender。
 *
 * <p>日志即告警源：任何代码里打的 ERROR 日志，秒级推送到钉钉/企微，
 * 故障发现从「人工翻日志小时级」到「推送秒级」。挂接方式见
 * AlertAppenderConfig——套 AsyncAppender，推送不阻塞业务日志
 * （webhook 网络调用毫秒~秒级，同步打日志路径上就是事故）。</p>
 *
 * <p>Appender 由 logback 在 Spring 上下文就绪前创建，AlertService
 * 通过 ApplicationContextHolder 懒获取；取不到（启动早期日志）
 * 直接跳过，不报错。</p>
 */
@Slf4j
public class ErrorLogAlertAppender extends AppenderBase<ILoggingEvent> {

    /** 堆栈摘要行数：防长栈刷屏 */
    private static final int STACK_LINES = 5;

    @Override
    protected void append(ILoggingEvent event) {
        if (!Level.ERROR.equals(event.getLevel())) {
            return;
        }
        AlertService alertService = ApplicationContextHolder.getBean(AlertService.class);
        if (alertService == null) {
            // 启动早期（Spring 未就绪）的 ERROR 直接跳过
            return;
        }
        try {
            alertService.send(AlertMessage.logError(
                    event.getLoggerName(), event.getFormattedMessage(), stackSummary(event)));
        } catch (Exception e) {
            // 告警失败绝不影响业务日志链路
            log.debug("ERROR 日志告警推送失败：{}", e.getMessage());
        }
    }

    protected String stackSummary(ILoggingEvent event) {
        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder("stack: ").append(throwable.getClassName())
                .append(": ").append(throwable.getMessage()).append('\n');
        StackTraceElementProxy[] trace = throwable.getStackTraceElementProxyArray();
        for (int i = 0; i < Math.min(STACK_LINES, trace.length); i++) {
            sb.append("    at ").append(trace[i]).append('\n');
        }
        if (trace.length > STACK_LINES) {
            sb.append("    ... (").append(trace.length - STACK_LINES).append(" more)");
        }
        return sb.toString();
    }
}

package com.example.sal.config;

import ch.qos.logback.classic.AsyncAppender;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import com.example.sal.alert.ErrorLogAlertAppender;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;

/**
 * 把 ERROR 告警 Appender 挂到 root logger：
 *
 * <p>① 自定义 Appender（同步逻辑：级别过滤 + 推送）
 * ② 包进 AsyncAppender（推送是 webhook 网络调用，绝不能阻塞业务
 * 打日志的线程；队列有界，满了丢弃告警保业务）
 * ③ addAppender 到 root——此后任何 ERROR 日志秒级触达钉钉/企微。</p>
 *
 * <p>不用 XML 声明的原因：Appender 需要 Spring Bean（AlertService），
 * XML 引用 Spring Bean 需 evaluator 插件，程序挂接更直白。</p>
 */
@Configuration
public class AlertAppenderConfig {

    @PostConstruct
    public void attach() {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);

        ErrorLogAlertAppender alertAppender = new ErrorLogAlertAppender();
        alertAppender.setContext(context);
        alertAppender.setName("ERROR_ALERT");
        alertAppender.start();

        AsyncAppender async = new AsyncAppender();
        async.setContext(context);
        async.setName("ASYNC_ERROR_ALERT");
        async.setQueueSize(500);            // 有界：告警风暴不撑爆内存
        async.setDiscardingThreshold(0);    // 队列满不丢弃（ERROR 都值得推，由冷却逻辑限频）
        async.setNeverBlock(true);          // 队列满时调用线程不阻塞，直接丢（保业务优先）
        async.addAppender(alertAppender);
        async.start();

        root.addAppender(async);
    }
}

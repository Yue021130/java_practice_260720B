package com.example.sal.config;

import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/**
 * 静态持有 Spring 上下文：logback Appender 由日志框架实例化
 * （不走 Spring），推送服务只能靠它懒获取。
 */
@Component
public class ApplicationContextHolder implements ApplicationContextAware {

    private static ApplicationContext context;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        ApplicationContextHolder.context = applicationContext;
    }

    /** 取 Bean；上下文未就绪返回 null（启动早期日志场景） */
    public static <T> T getBean(Class<T> type) {
        return context == null ? null : context.getBean(type);
    }
}

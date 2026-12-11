package com.example.evt.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.lang.reflect.Method;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步化配置：事件专用线程池 + 异步异常兜底处理器。
 *
 * <p>矩阵 ASYNC 组合的教学支撑：void 返回的 @Async 方法抛异常
 * **不会传播给调用方**（调用方早就返回了），异常最终落到
 * {@link AsyncUncaughtExceptionHandler}——不配它，异常无声无息
 * 地消失；配了它，至少留下日志。这是「异步异常被吞」的标准治理。</p>
 */
@Slf4j
@Configuration
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    @Bean("eventExecutor")
    public ThreadPoolTaskExecutor eventExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("evt-async-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        return executor;
    }

    @Override
    public Executor getAsyncExecutor() {
        return eventExecutor();
    }

    /** 异步异常的兜底出口：void @Async 方法的异常全部汇聚到这里 */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (Throwable ex, Method method, Object... params) ->
                log.error("异步方法 [{}#{}] 异常被捕获（调用方收不到，这里是唯一出口）",
                        method.getDeclaringClass().getSimpleName(), method.getName(), ex);
    }
}

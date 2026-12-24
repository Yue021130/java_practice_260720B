package com.example.jsl;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第50章启动类：结构化 JSON 日志实战。
 *
 * <p>核心：structured profile 下用 LoggingEventCompositeJsonEncoder
 * 字段级配方输出 JSON 日志（timestamp/level/logger/message/MDC 的
 * traceId+userId/业务字段/单字段 stack_trace），写文件供检索接口
 * 读取——前端模拟 ELK「按字段检索」，体验日志从文本变数据。</p>
 */
@SpringBootApplication
@MapperScan("com.example.jsl.mapper")
public class JslApplication {

    public static void main(String[] args) {
        SpringApplication.run(JslApplication.class, args);
        System.out.println("\n>>> 第50章启动成功（默认文本日志；-Dspring.profiles.active=structured 开启 JSON） <<<\n");
    }
}

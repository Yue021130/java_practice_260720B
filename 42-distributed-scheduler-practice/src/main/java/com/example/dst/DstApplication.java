package com.example.dst;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 第42章启动类：分布式定时任务实战。
 *
 * <p>业务背景：文档三大主题落地——Redis 分布式锁（SET NX EX +
 * Lua 释放）保证多实例下任务不重复执行；任务定义与 cron 存库，
 * DynamicScheduler 每次触发重查表达式实现动态 Cron；持锁实例
 * 崩溃后租约到期，其他实例自动接管（故障转移 = 租约 + 抢占，
 * 不需要心跳协议）。</p>
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.example.dst.mapper")
public class DstApplication {

    public static void main(String[] args) {
        SpringApplication.run(DstApplication.class, args);
        System.out.println("\n>>> 第42章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

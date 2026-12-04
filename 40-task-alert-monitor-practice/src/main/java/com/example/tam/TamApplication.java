package com.example.tam;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 第40章启动类：定时任务监控与告警实战。
 *
 * <p>业务背景：定时任务的执行时间、成功率/失败率监控；任务异常
 * 时通过告警通道通知。按需求告警抽象为 AlertChannel 接口，
 * 内置企业微信（群机器人 webhook）与邮件两个实现，新增通道
 * 只需实现接口——对照原文档的钉钉单通道设计。</p>
 *
 * <p>@EnableScheduling：演示任务（订单统计/数据同步/报表生成）
 * 由 Spring 调度执行，TaskMonitor 包装统计。</p>
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.example.tam.mapper")
public class TamApplication {

    public static void main(String[] args) {
        SpringApplication.run(TamApplication.class, args);
        System.out.println("\n>>> 第40章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

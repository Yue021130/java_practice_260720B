package com.example.ao;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第53章启动类：异步任务编排实战。
 *
 * <p>下单编排引擎：创建订单 → 并行发券/积分/通知（CompletableFuture
 * allOf + orTimeout 超时）→ 关键任务失败按 Saga 逆序补偿回滚订单，
 * 非关键任务失败只告警。串行/并行/超时/异常回滚四个关键词全落地。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.ao.mapper")
public class AoApplication {

    public static void main(String[] args) {
        SpringApplication.run(AoApplication.class, args);
        System.out.println("\n>>> 第53章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

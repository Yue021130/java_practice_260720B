package com.example.evt;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第44章启动类：Spring 事件机制异步化与事务边界实战。
 *
 * <p>业务背景：同一订单创建事务发布事件，6 种「监听器类型 × 异常」
 * 组合的表现矩阵——同步监听器在事务里抛异常导致**主事务回滚**的坑、
 * 异步监听器异常被吞、BEFORE_COMMIT 异常同样回滚、AFTER_COMMIT 提交
 * 后安全执行。前端逐组合点按，观察订单是否落库/异常归属。</p>
 *
 * <p>@EnableAsync：异步监听器与事件线程池的前提（缺了它 @Async 静默
 * 退回同步执行，矩阵里的 ASYNC 组合会表现成同步）。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.evt.mapper")
public class EvtApplication {

    public static void main(String[] args) {
        SpringApplication.run(EvtApplication.class, args);
        System.out.println("\n>>> 第44章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

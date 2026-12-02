package com.example.dqp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 第39章启动类：生产级延迟队列实战。
 *
 * <p>业务背景：订单超时自动取消——Redis ZSET 延迟队列
 * （score=到期时间戳 + Lua 原子抢单）+ @Scheduled 定时消费 +
 * DB 兜底补偿扫描；优雅停机（graceful shutdown + 定时任务
 * 生命周期管理 + 在途任务排空）与重启恢复是本章招牌。</p>
 *
 * <p>@EnableScheduling：开启 @Scheduled 定时任务。消费 tick 与
 * 补偿扫描都由 Spring 调度线程池托管——这是优雅停机的基础：
 * 停机时容器自动停止触发新任务，在途任务由业务线程池等待排空。</p>
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.example.dqp.mapper")
public class DqpApplication {

    public static void main(String[] args) {
        SpringApplication.run(DqpApplication.class, args);
        System.out.println("\n>>> 第39章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

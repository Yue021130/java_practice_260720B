package com.example.bwp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第41章启动类：批量任务进度 WebSocket 实时推送实战。
 *
 * <p>业务背景：批量任务（导入/同步）执行进度通过 WebSocket 实时
 * 推送到前端——对比 37 章的轮询方案，本章是推送版：STOMP 订阅模型、
 * 握手鉴权、断线快照补偿、优雅停机广播。</p>
 *
 * <p>@EnableAsync：进度事件异步广播，任务执行线程不被推送阻塞。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.bwp.mapper")
public class BwpApplication {

    public static void main(String[] args) {
        SpringApplication.run(BwpApplication.class, args);
        System.out.println("\n>>> 第41章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

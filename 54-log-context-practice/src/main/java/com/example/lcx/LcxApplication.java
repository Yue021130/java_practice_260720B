package com.example.lcx;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第54章启动类：统一日志上下文实战。
 *
 * <p>每行日志自带身份标签：traceId / userId / clientIp /
 * requestPath / method——MDC 统一注入，检索时可按任一字段切分。
 * 关键坑：Filter 必须在 Sa-Token 认证之后才有 userId，
 * 顺序错了 userId 永远是 anonymous。</p>
 */
@SpringBootApplication
@MapperScan("com.example.lcx.mapper")
public class LcxApplication {

    public static void main(String[] args) {
        SpringApplication.run(LcxApplication.class, args);
        System.out.println("\n>>> 第54章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

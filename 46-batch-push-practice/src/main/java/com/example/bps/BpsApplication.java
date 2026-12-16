package com.example.bps;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第46章启动类：批量消息推送优化实战。
 *
 * <p>业务背景：百万级站内信推送的内存控制——分片（范围切片避免
 * 深分页）+ 有界线程池（背压）+ 逐片加载（内存 O(片大小)），
 * 对照 naive 全量加载的内存爆炸。配限速器保护下游网关。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.bps.mapper")
public class BpsApplication {

    public static void main(String[] args) {
        SpringApplication.run(BpsApplication.class, args);
        System.out.println("\n>>> 第46章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

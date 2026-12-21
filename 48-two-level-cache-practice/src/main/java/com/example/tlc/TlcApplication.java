package com.example.tlc;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第48章启动类：Redis + Caffeine 二级缓存生产化实战。
 *
 * <p>与第33章的关系：33 章是自研 TwoLevelCache 的【教学版】
 *（静态双写、单机失效、无预热）；本章是【生产化 v2】——
 * 热度驱动热冷分层（Caffeine 淘汰机制天然让热数据留本地、
 * 冷数据只留 Redis）+ 失效广播（多实例一致性）+ 预热。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.tlc.mapper")
public class TlcApplication {

    public static void main(String[] args) {
        SpringApplication.run(TlcApplication.class, args);
        System.out.println("\n>>> 第48章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

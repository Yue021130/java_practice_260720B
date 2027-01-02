package com.example.alg;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第55章启动类：日志异步写入优化实战。
 *
 * <p>核心问题：同步日志的 IO 在业务线程上，高并发下日志是隐形
 * 吞吐杀手。本章用 AsyncAppender 对照实验：sync profile vs async
 * profile 同一业务方法的 TPS 差异，加上三个队列参数的语义。</p>
 */
@SpringBootApplication
@MapperScan("com.example.alg.mapper")
public class AlgApplication {

    public static void main(String[] args) {
        SpringApplication.run(AlgApplication.class, args);
        System.out.println("\n>>> 第55章启动成功（默认同步；-Dspring.profiles.active=async 开异步） <<<\n");
    }
}

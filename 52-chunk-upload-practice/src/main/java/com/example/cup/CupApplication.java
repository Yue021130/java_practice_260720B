package com.example.cup;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第52章启动类：大文件分片上传与断点续传实战。
 *
 * <p>核心协议：init（秒传判定/续传状态）→ chunk（分片幂等）→
 * complete（合并 + 整文件 hash 校验 + 原子 rename）。前端 SparkMD5
 * 算整文件指纹，3 并发上传，断线恢复由 init 返回的已传索引驱动。</p>
 */
@SpringBootApplication
@MapperScan("com.example.cup.mapper")
public class CupApplication {

    public static void main(String[] args) {
        SpringApplication.run(CupApplication.class, args);
        System.out.println("\n>>> 第52章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

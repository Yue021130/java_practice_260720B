package com.example.lkp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第45章启动类：乐观锁 vs 悲观锁实战。
 *
 * <p>业务背景：并发扣库存的丢失更新问题——三种修法对照（无锁反面
 * 教材 / @Version 乐观锁 + 重试 / SELECT FOR UPDATE 悲观锁），
 * 并发实证矩阵 + ABA 问题专项（版本号为何天然免疫）。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.lkp.mapper")
public class LkpApplication {

    public static void main(String[] args) {
        SpringApplication.run(LkpApplication.class, args);
        System.out.println("\n>>> 第45章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

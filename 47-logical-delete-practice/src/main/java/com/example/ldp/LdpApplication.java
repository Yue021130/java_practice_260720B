package com.example.ldp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第47章启动类：MyBatis-Plus 逻辑删除的坑实战。
 *
 * <p>三大坑：唯一索引冲突（删除后重建同名——时间戳 deleted 方案）、
 * 查询自动过滤的范围（MP 方法链自动加 deleted=0，手写 SQL 不加）、
 * 恢复数据的两难（恢复时唯一冲突与审计）。</p>
 */
@SpringBootApplication
@MapperScan("com.example.ldp.mapper")
public class LdpApplication {

    public static void main(String[] args) {
        SpringApplication.run(LdpApplication.class, args);
        System.out.println("\n>>> 第47章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

package com.example.bip;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 第49章启动类：批量插入与更新最佳实践实战。
 *
 * <p>三大方式实测对比：LOOP 逐条（反面教材）/ FOREACH 大 SQL /
 * JDBC_BATCH（主角——URL 必须 rewriteBatchedStatements=true，否则
 * batch 被驱动逐条发送，跟 LOOP 一样慢）。分批提交事务粒度对照。</p>
 */
@SpringBootApplication
@MapperScan("com.example.bip.mapper")
public class BipApplication {

    public static void main(String[] args) {
        SpringApplication.run(BipApplication.class, args);
        System.out.println("\n>>> 第49章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

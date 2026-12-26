package com.example.sal;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第51章启动类：敏感操作与日志异常实时告警实战。
 *
 * <p>告警源三分法中的「日志驱动」：自定义 logback Appender 把
 * ERROR 日志实时推送钉钉/企微（秒级发现），加 @SensitiveOp 注解
 * AOP 把敏感操作（删除/导出/改权限）变成实时告警。与 40 章任务
 * 告警（统计驱动）分工互补。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.sal.mapper")
public class SalApplication {

    public static void main(String[] args) {
        SpringApplication.run(SalApplication.class, args);
        System.out.println("\n>>> 第51章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

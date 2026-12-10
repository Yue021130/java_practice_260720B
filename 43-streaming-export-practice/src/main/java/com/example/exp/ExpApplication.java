package com.example.exp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 第43章启动类：千万级数据导出优化实战。
 *
 * <p>业务背景：大表导出的内存问题——全量加载 OOM、深分页越翻越慢。
 * 三种方式正反对照：naive（全量，反面教材）/ paged（分页循环）
 * / stream（MyBatis Cursor 游标流式，本章主角：fetchSize=MIN_VALUE
 * + 事务全程持有 + 逐行写响应流，内存恒定 O(批大小)）。</p>
 */
@SpringBootApplication
@EnableAsync
@MapperScan("com.example.exp.mapper")
public class ExpApplication {

    public static void main(String[] args) {
        SpringApplication.run(ExpApplication.class, args);
        System.out.println("\n>>> 第43章启动成功，springdoc 文档: http://localhost:8080/swagger-ui.html <<<\n");
    }
}

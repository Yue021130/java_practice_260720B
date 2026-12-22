package com.example.bip.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

/**
 * rewriteBatchedStatements 配置锁定：JDBC URL 必须带该参数，
 * 删掉它 JDBC_BATCH 就退回逐条发送——改动必须改测试（防回归）。
 */
class RewriteBatchedStatementsConfigTest {

    @Test
    @DisplayName("数据源 URL 必须包含 rewriteBatchedStatements=true")
    void urlContainsRewriteFlag() throws Exception {
        String yml = new String(Files.readAllBytes(
                Paths.get("src/main/resources/application.yml")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(yml.contains("rewriteBatchedStatements=true"),
                "JDBC URL 必须开 rewriteBatchedStatements——false 时 batch 逐条发送，与 LOOP 无异");
    }
}

package com.example.alg.lab;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 配置锁定：logback-spring.xml 的双 profile 结构。
 */
class LoggingConfigTest {

    @Test
    @DisplayName("sync/async 双 profile 都在，async 包 AsyncAppender")
    void dualProfiles() throws Exception {
        String xml = new String(Files.readAllBytes(
                Paths.get("src/main/resources/logback-spring.xml")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(xml.contains("springProfile name=\"!async\""), "必须有 sync 分支");
        assertTrue(xml.contains("springProfile name=\"async\""), "必须有 async 分支");
        assertTrue(xml.contains("AsyncAppender"), "async 分支必须有 AsyncAppender");
        assertTrue(xml.contains("neverBlock"), "必须有 neverBlock 参数");
        assertTrue(xml.contains("discardingThreshold"), "必须有 discardingThreshold 参数");
        assertTrue(xml.contains("queueSize"), "必须有 queueSize 参数");
    }
}

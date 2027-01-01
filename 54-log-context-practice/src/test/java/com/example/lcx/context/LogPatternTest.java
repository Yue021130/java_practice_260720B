package com.example.lcx.context;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 日志配置锁定：pattern 必须包含全部五个 MDC 字段。
 */
class LogPatternTest {

    @Test
    @DisplayName("pattern 包含 traceId/userId/clientIp/requestPath/method 五个身份字段")
    void patternHasAllFields() throws Exception {
        String xml = new String(Files.readAllBytes(
                Paths.get("src/main/resources/logback-spring.xml")), java.nio.charset.StandardCharsets.UTF_8);
        for (String field : new String[]{"traceId", "userId", "clientIp", "requestPath", "method"}) {
            assertTrue(xml.contains("%X{" + field), "pattern 必须包含字段 " + field);
        }
    }
}

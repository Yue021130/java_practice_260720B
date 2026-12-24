package com.example.jsl.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 日志配置锁定与检索逻辑单测。
 */
class LoggingConfigAndQueryTest {

    @Test
    @DisplayName("logback-spring.xml：structured profile 用 Composite encoder 且含关键字段配方")
    void configHasStructuredProfile() throws Exception {
        String xml = new String(Files.readAllBytes(
                Paths.get("src/main/resources/logback-spring.xml")), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(xml.contains("springProfile name=\"structured\""), "必须有 structured profile");
        assertTrue(xml.contains("LoggingEventCompositeJsonEncoder"), "字段级配方 encoder");
        assertTrue(xml.contains("<mdc/>"), "MDC 配方（traceId/userId 成字段）");
        assertTrue(xml.contains("<stackTrace/>"), "异常栈单字段配方");
        assertTrue(xml.contains("<arguments/>"), "业务字段配方");
    }

    @Test
    @DisplayName("extractField：从 JSON 日志行取字段")
    void extractField() {
        String line = "{\"level\":\"INFO\",\"trace_id\":\"t-1\",\"message\":\"hello\"}";
        assertEquals("INFO", LogQueryService.extractField(line, "level"));
        assertEquals("t-1", LogQueryService.extractField(line, "trace_id"));
        assertEquals("", LogQueryService.extractField(line, "not_exist"));
        assertEquals("", LogQueryService.extractField("not-json", "level"));
    }

    @Test
    @DisplayName("检索的与逻辑语义：level+traceId+keyword 同时匹配才返回")
    void queryAndLogic() throws Exception {
        // 造一个临时日志文件验证 LogQueryService 的匹配分支
        java.nio.file.Path dir = Paths.get("logs");
        if (!Files.exists(dir)) {
            Files.createDirectories(dir);
        }
        java.nio.file.Path log = dir.resolve("app.json");
        String backup = Files.exists(log) ? new String(Files.readAllBytes(log)) : null;
        try {
            Files.write(log, java.util.Arrays.asList(
                    "{\"level\":\"INFO\",\"trace_id\":\"aaa\",\"message\":\"订单创建\"}",
                    "{\"level\":\"ERROR\",\"trace_id\":\"bbb\",\"message\":\"订单支付失败\"}",
                    "{\"level\":\"INFO\",\"trace_id\":\"aaa\",\"message\":\"库存扣减\"}"));
            LogQueryService service = new LogQueryService();

            List<LogQueryService.LogEntry> all = service.query(null, null, null, 50);
            assertEquals(3, all.size());

            List<LogQueryService.LogEntry> errors = service.query("ERROR", null, null, 50);
            assertEquals(1, errors.size());
            assertEquals("bbb", errors.get(0).getTraceId());

            List<LogQueryService.LogEntry> byTrace = service.query(null, "aaa", null, 50);
            assertEquals(2, byTrace.size());

            List<LogQueryService.LogEntry> and = service.query("INFO", "aaa", "库存", 50);
            assertEquals(1, and.size(), "三个条件与逻辑");
        } finally {
            if (backup != null) {
                Files.write(log, backup.getBytes());
            } else {
                Files.deleteIfExists(log);
            }
        }
    }
}

package com.example.jsl.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.logstash.logback.encoder.LogstashEncoder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JSON 日志编码单测：真实编码日志事件，验证输出可解析、
 * MDC 成字段、多行异常栈单字段化——这是「日志变数据」的根基。
 */
class JsonLogEncodingTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private LoggingEvent event(String msg, Level level) {
        Logger logger = (Logger) LoggerFactory.getLogger("com.example.jsl.OrderService");
        LoggingEvent event = new LoggingEvent(
                this.getClass().getName(), logger, level, msg, null, null);
        event.setTimeStamp(System.currentTimeMillis());
        return event;
    }

    @Test
    @DisplayName("编码输出是合法单行 JSON 且含 message/level 字段")
    void encodableAsJson() throws IOException {
        LogstashEncoder encoder = new LogstashEncoder();
        encoder.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        encoder.start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        encoder.encode(event("订单支付成功", Level.INFO), out);
        String line = out.toString("UTF-8").trim();
        encoder.stop();

        JsonNode node = mapper.readTree(line); // 解析失败即非合法 JSON
        assertEquals("订单支付成功", node.get("message").asText());
        assertEquals("INFO", node.get("level").asText());
        assertEquals("com.example.jsl.OrderService", node.get("logger_name").asText());
    }

    @Test
    @DisplayName("MDC 字段自动成为 JSON 平级字段（trace_id/user_id）")
    void mdcBecomesFields() throws IOException {
        MDC.put("traceId", "trace-abc-123");
        MDC.put("userId", "admin");
        LogstashEncoder encoder = new LogstashEncoder();
        encoder.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        encoder.start();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        encoder.encode(event("带链路的日志", Level.INFO), out);
        MDC.clear();
        encoder.stop();

        JsonNode node = mapper.readTree(out.toString("UTF-8").trim());
        // LogstashEncoder 默认保持 MDC 原 key 名（traceId）；
        // snake_case（trace_id）是 Composite 配方里字段转换的产物——两个 encoder 的差异点
        assertEquals("trace-abc-123", node.get("traceId").asText());
        assertEquals("admin", node.get("userId").asText());
    }

    @Test
    @DisplayName("多行异常栈序列化为单个 stack_trace 字段——输出仍是单行合法 JSON")
    void stackTraceSingleField() throws IOException {
        try {
            throw new IllegalStateException("模拟支付网关超时");
        } catch (IllegalStateException e) {
            LoggingEvent event = event("订单支付失败", Level.ERROR);
            event.setThrowableProxy(new ch.qos.logback.classic.spi.ThrowableProxy(e));

            LogstashEncoder encoder = new LogstashEncoder();
            encoder.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
            encoder.start();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            encoder.encode(event, out);
            encoder.stop();

            String line = out.toString("UTF-8").trim();
            assertFalse(line.contains("\n"), "JSON 日志必须单行输出（ELK 按行采集）");
            JsonNode node = mapper.readTree(line);
            String stack = node.get("stack_trace").asText();
            assertTrue(stack.contains("IllegalStateException"));
            assertTrue(stack.contains("模拟支付网关超时"));
        }
    }
}

package com.example.jsl.logging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 日志检索服务：读取 structured 模式写出的 JSON 日志文件，
 * 按 level/traceId/关键词过滤——**模拟 ELK 的按字段检索**，
 * 让前端体验「日志变数据」后与 grep 文本的区别。
 *
 * <p>生产里这步由 Filebeat/Logstash 采集进 Elasticsearch 完成；
 * 本章单机模拟，检索逻辑（字段过滤）与 ES 查询语义一致。</p>
 */
@Slf4j
@Service
public class LogQueryService {

    private static final Path LOG_FILE = Paths.get("logs/app.json");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_LINES = 200;

    /**
     * 检索日志（与逻辑：级别精确匹配 + traceId 匹配 + 关键词包含于整条 JSON）。
     *
     * @return 解析后的日志条目（含原始 JSON）
     */
    public List<LogEntry> query(String level, String traceId, String keyword, int limit) throws IOException {
        if (!Files.exists(LOG_FILE)) {
            return Collections.emptyList();
        }
        List<String> all = Files.readAllLines(LOG_FILE);
        // 只处理最后 MAX_LINES 行，防大文件拖垮演示
        List<String> lines = all.size() <= MAX_LINES
                ? all
                : all.subList(all.size() - MAX_LINES, all.size());
        List<LogEntry> result = new ArrayList<>();
        for (String line : lines) {
            if (line.trim().isEmpty()) {
                continue;
            }
            try {
                JsonNode node = MAPPER.readTree(line);
                if (!matchLevel(node, level) || !matchTraceId(node, traceId) || !matchKeyword(line, keyword)) {
                    continue;
                }
                result.add(new LogEntry(
                        text(node, "@timestamp"),
                        text(node, "level"),
                        text(node, "logger_name"),
                        text(node, "message"),
                        text(node, "trace_id"),
                        line));
            } catch (IOException e) {
                // 跳过非 JSON 行（如启动横幅）
            }
            if (result.size() >= limit) {
                break;
            }
        }
        return result;
    }

    private boolean matchLevel(JsonNode node, String level) {
        return level == null || level.isEmpty() || level.equalsIgnoreCase(text(node, "level"));
    }

    private boolean matchTraceId(JsonNode node, String traceId) {
        return traceId == null || traceId.isEmpty() || traceId.equals(text(node, "trace_id"));
    }

    private boolean matchKeyword(String rawLine, String keyword) {
        return keyword == null || keyword.isEmpty() || rawLine.contains(keyword);
    }

    /** 从 JSON 节点取字符串字段（缺失返回空串） */
    public static String extractField(String jsonLine, String field) {
        try {
            JsonNode node = MAPPER.readTree(jsonLine);
            return text(node, field);
        } catch (IOException e) {
            return "";
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode n = node.get(field);
        return n == null ? "" : n.asText();
    }

    @Value
    public static class LogEntry {
        String timestamp;
        String level;
        String logger;
        String message;
        String traceId;
        /** 原始 JSON 行（前端展开美化展示） */
        String rawJson;
    }
}

package com.example.exp.export;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CSV 写入器单测：转义规则与写出内容。
 */
class CsvWriterTest {

    @Test
    @DisplayName("普通字段逗号拼接，含逗号/引号/换行的字段被引号包裹且引号双写")
    void escaping() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (CsvWriter csv = new CsvWriter(out)) {
            csv.writeRow(Arrays.asList("a", "b,c", "d\"e", "f\ng", null));
        }
        String content = out.toString("UTF-8");
        // BOM + 一行
        assertTrue(content.startsWith("\ufeff"));
        String line = content.substring(1).trim();
        assertEquals("a,\"b,c\",\"d\"\"e\",\"f\ng\",", line);
    }

    @Test
    @DisplayName("表头与多行写出顺序正确")
    void headerAndRows() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (CsvWriter csv = new CsvWriter(out)) {
            csv.writeHeader(Arrays.asList("ID", "名称"));
            csv.writeRow(Arrays.asList("1", "订单A"));
            csv.writeRow(Arrays.asList("2", "订单B"));
        }
        String[] lines = out.toString("UTF-8").substring(1).split("\r?\n");
        assertEquals(3, lines.length);
        assertEquals("ID,名称", lines[0]);
        assertEquals("2,订单B", lines[2]);
    }
}

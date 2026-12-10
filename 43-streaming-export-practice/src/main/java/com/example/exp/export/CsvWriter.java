package com.example.exp.export;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 轻量 CSV 写入器：逐行写 + 显式 flush——流式导出的关键不是
 * 「用什么格式」，而是**每写一批就 flush 到下游**（HTTP 响应流/
 * 文件流），让内存里只驻留当前批。
 *
 * <p>转义规则（RFC 4180 子集）：包含逗号/引号/换行的字段加引号，
 * 字段内引号双写。</p>
 */
public class CsvWriter implements AutoCloseable {

    private final PrintWriter writer;

    public CsvWriter(OutputStream out) {
        // UTF-8 带 BOM，Excel 直接打开中文不乱码
        this.writer = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        writeBom();
    }

    private void writeBom() {
        writer.write('\ufeff');
    }

    public void writeHeader(List<String> columns) {
        writeRow(columns);
    }

    public void writeRow(List<String> fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escape(fields.get(i)));
        }
        writer.println(sb.toString());
    }

    /** 每 N 行主动 flush 一次：平衡下游吞吐与内存驻留 */
    public void flush() {
        writer.flush();
    }

    @Override
    public void close() throws IOException {
        writer.flush();
        writer.close();
    }

    private String escape(String field) {
        if (field == null) {
            return "";
        }
        if (field.contains(",") || field.contains("\"") || field.contains("\n")) {
            return '"' + field.replace("\"", "\"\"") + '"';
        }
        return field;
    }
}

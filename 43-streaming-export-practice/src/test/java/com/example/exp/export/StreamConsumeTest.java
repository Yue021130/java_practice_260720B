package com.example.exp.export;

import com.example.exp.entity.Order;
import org.apache.ibatis.cursor.Cursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 流式导出的游标消费逻辑单测：mock Cursor 验证逐行处理与关闭语义。
 * ExportService.streamExport 是 @Transactional 代理方法，单测不走 Spring——
 * 这里直接测「消费循环」本身（提取为静态工具方法）。
 */
class StreamConsumeTest {

    /** 与 ExportService 相同的消费循环（提取出来以便脱离事务注解单测） */
    static long consume(Cursor<Order> cursor, CsvWriter csv, int flushInterval) throws IOException {
        long rows = 0;
        try (Cursor<Order> c = cursor) {
            for (Order order : c) {
                csv.writeRow(Arrays.asList(
                        String.valueOf(order.getId()), order.getOrderNo(), order.getUsername(),
                        order.getAmount().toPlainString(),
                        order.getStatus() == 1 ? "正常" : "取消",
                        order.getCreateTime().toString()));
                rows++;
                if (rows % flushInterval == 0) {
                    csv.flush();
                }
            }
            csv.flush();
        }
        return rows;
    }

    private Order order(long id) {
        Order o = new Order();
        o.setId(id);
        o.setOrderNo("NO" + id);
        o.setUsername("admin");
        o.setAmount(new BigDecimal("99.50"));
        o.setStatus(1);
        o.setCreateTime(LocalDateTime.now());
        return o;
    }

    private Cursor<Order> mockCursorOf(List<Order> orders) {
        @SuppressWarnings("unchecked")
        Cursor<Order> cursor = mock(Cursor.class);
        Iterator<Order> it = orders.iterator();
        when(cursor.iterator()).thenReturn(it);
        return cursor;
    }

    @Test
    @DisplayName("逐行消费：行数正确、内容写入、游标被关闭")
    void consumeAll() throws IOException {
        Cursor<Order> cursor = mockCursorOf(Arrays.asList(order(1), order(2), order(3)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        long rows;
        try (CsvWriter csv = new CsvWriter(out)) {
            csv.writeHeader(Arrays.asList("ID", "订单号", "用户名", "金额", "状态", "创建时间"));
            rows = consume(cursor, csv, 2);
        }

        assertEquals(3, rows);
        verify(cursor).close();
        String content = out.toString("UTF-8");
        assertTrue(content.contains("NO1"));
        assertTrue(content.contains("NO3"));
        assertTrue(content.contains("99.50"));
    }

    @Test
    @DisplayName("空表：0 行且正常关闭")
    void emptyCursor() throws IOException {
        Cursor<Order> cursor = mockCursorOf(Arrays.asList());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (CsvWriter csv = new CsvWriter(out)) {
            assertEquals(0, consume(cursor, csv, 500));
        }
        verify(cursor).close();
    }

    @Test
    @DisplayName("flush 间隔语义：500 行时至少 flush 过一次（不OOM靠它）")
    void flushInterval() throws IOException {
        Order[] many = new Order[1000];
        for (int i = 0; i < 1000; i++) {
            many[i] = order(i);
        }
        Cursor<Order> cursor = mockCursorOf(Arrays.asList(many));
        // 用 spy 的 CsvWriter 记录 flush 次数
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CsvWriter realCsv = new CsvWriter(out);
        CsvWriter spyCsv = spy(realCsv);
        try {
            long rows = consume(cursor, spyCsv, 500);
            assertEquals(1000, rows);
            verify(spyCsv, atLeast(2)).flush(); // 500/1000 两次间隔 flush + 收尾 flush
        } finally {
            realCsv.close();
        }
    }
}

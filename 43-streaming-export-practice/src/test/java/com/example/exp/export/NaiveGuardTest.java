package com.example.exp.export;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.exp.entity.Order;
import com.example.exp.mapper.OrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 全量导出保护上限单测：超过 5 万行拒绝执行（反面教材不真炸内存）。
 */
class NaiveGuardTest {

    private OrderMapper orderMapper;
    private ExportService exportService;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        exportService = new ExportService(orderMapper);
    }

    private List<Order> orders(int n) {
        List<Order> list = new ArrayList<>(n);
        for (long i = 1; i <= n; i++) {
            Order o = new Order();
            o.setId(i);
            o.setOrderNo("NO" + i);
            o.setUsername("admin");
            o.setAmount(new BigDecimal("10.00"));
            o.setStatus(1);
            o.setCreateTime(LocalDateTime.now());
            list.add(o);
        }
        return list;
    }

    @Test
    @DisplayName("超过保护上限：拒绝并提示用流式导出")
    void overLimitRejected() {
        when(orderMapper.selectCount(any())).thenReturn(100_000L);
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> exportService.naiveExport(new ByteArrayOutputStream()));
        assertTrue(e.getMessage().contains("流式导出"));
        verify(orderMapper, never()).selectList(any(LambdaQueryWrapper.class));
    }

    @Test
    @DisplayName("上限内：正常导出且统计记录行数")
    void underLimitOk() throws Exception {
        when(orderMapper.selectCount(any())).thenReturn(10L);
        when(orderMapper.selectList(any())).thenReturn(orders(10));

        ExportService.ExportRecord record = exportService.naiveExport(new ByteArrayOutputStream());

        assertEquals(10, record.getRows());
        assertEquals("naive", record.getMode());
        assertTrue(record.getPeakMb() >= 0);
        ExportService.ExportStats stats = exportService.stats();
        assertEquals(10, stats.getNaive().getRows());
    }
}

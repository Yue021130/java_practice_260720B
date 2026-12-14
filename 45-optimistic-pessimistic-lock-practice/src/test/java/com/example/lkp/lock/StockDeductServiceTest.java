package com.example.lkp.lock;

import com.example.lkp.entity.Stock;
import com.example.lkp.mapper.StockMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * 并发实证与 ABA 演示单测（mock Mapper，真实线程）。
 */
class StockDeductServiceTest {

    @Test
    @DisplayName("并发实验 NONE 模式：mock 全部成功，聚合结果正确")
    void concurrentAggregation() {
        StockMapper stockMapper = mock(StockMapper.class);
        when(stockMapper.deductNone(anyLong())).thenReturn(1);
        Stock after = new Stock();
        after.setStock(950);
        when(stockMapper.selectById(anyLong())).thenReturn(after);

        StockDeductService service = new StockDeductService(stockMapper);
        StockDeductService.ConcurrentResult result = service.concurrentDeduct("NONE", 30, 1L);

        assertEquals(30, result.getThreads());
        assertEquals(30, result.getSuccess());
        assertEquals(0, result.getFailed());
        assertEquals(950, result.getFinalStock());
        assertTrue(result.getCostMs() >= 0);
    }

    @Test
    @DisplayName("ABA 演示：线程2 改回初值后，线程1 按旧版本提交被拒（版本号检出）")
    void abaDetectedByVersion() {
        StockMapper stockMapper = mock(StockMapper.class);
        // selectById 调用序列：t1读(v1) → t2读(v1) → t2再读(v2) → t2后读(v3)
        Stock v1 = versioned(1);
        Stock v2 = versioned(2);
        Stock v3 = versioned(3);
        when(stockMapper.selectById(1L))
                .thenReturn(v1)   // t1 读
                .thenReturn(v1)   // t2 读
                .thenReturn(v2)   // t2 改完再读
                .thenReturn(v3);  // 演示结果读
        when(stockMapper.deductOptimistic(eq(1L), anyInt()))
                .thenReturn(1)    // t2 第一次改成功 v1→v2
                .thenReturn(1)    // t2 第二次改成功 v2→v3
                .thenReturn(0);   // t1 按 v1 提交：冲突

        StockDeductService service = new StockDeductService(stockMapper);
        String demo = service.abaDemo(1L);

        assertTrue(demo.contains("冲突被拒绝"), "版本号必须检出 ABA 中间态");
        assertTrue(demo.contains("version=3"));
    }

    @Test
    @DisplayName("并发实验参数校验：线程数越界抛异常")
    void threadsBoundCheck() {
        StockDeductService service = new StockDeductService(mock(StockMapper.class));
        assertThrows(IllegalArgumentException.class,
                () -> service.concurrentDeduct("NONE", 1, 1L));
        assertThrows(IllegalArgumentException.class,
                () -> service.concurrentDeduct("NONE", 501, 1L));
    }

    private Stock versioned(int v) {
        Stock s = new Stock();
        s.setId(1L);
        s.setProductName("手机");
        s.setStock(100 - v + 1);
        s.setVersion(v);
        return s;
    }
}

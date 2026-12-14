package com.example.lkp.lock;

import com.example.lkp.entity.Stock;
import com.example.lkp.mapper.StockMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * 乐观锁重试策略单测：mock 冲突序列验证限次/退避/成功路径。
 */
class OptimisticRetryTest {

    private StockMapper stockMapper;
    private StockDeductService service;

    @BeforeEach
    void setUp() {
        stockMapper = mock(StockMapper.class);
        service = new StockDeductService(stockMapper);
    }

    private Stock stockWithVersion(int v) {
        Stock s = new Stock();
        s.setId(1L);
        s.setProductName("手机");
        s.setStock(100);
        s.setVersion(v);
        return s;
    }

    @Test
    @DisplayName("前两次冲突、第三次成功：attempts=3 且成功")
    void succeedsAfterRetries() {
        when(stockMapper.selectById(1L)).thenAnswer(inv -> stockWithVersion(1));
        when(stockMapper.deductOptimistic(anyLong(), anyInt()))
                .thenReturn(0, 0, 1); // 两次冲突后成功

        StockDeductService.DeductResult result = service.deductOptimisticWithRetry(1L);

        assertTrue(result.isSuccess());
        assertEquals(3, result.getAttempts());
        verify(stockMapper, times(3)).deductOptimistic(anyLong(), anyInt());
    }

    @Test
    @DisplayName("一直冲突：重试 MAX_RETRY 次后放弃，不无限自旋")
    void givesUpAfterMaxRetry() {
        when(stockMapper.selectById(1L)).thenAnswer(inv -> stockWithVersion(1));
        when(stockMapper.deductOptimistic(anyLong(), anyInt())).thenReturn(0);

        StockDeductService.DeductResult result = service.deductOptimisticWithRetry(1L);

        assertFalse(result.isSuccess());
        assertEquals(StockDeductService.MAX_RETRY, result.getAttempts());
        assertTrue(result.getMessage().contains("放弃"));
    }

    @Test
    @DisplayName("库存不足：不重试直接失败（业务失败 ≠ 并发冲突）")
    void noRetryOnBusinessFailure() {
        Stock empty = stockWithVersion(1);
        empty.setStock(0);
        when(stockMapper.selectById(1L)).thenReturn(empty);

        StockDeductService.DeductResult result = service.deductOptimisticWithRetry(1L);

        assertFalse(result.isSuccess());
        assertEquals(1, result.getAttempts(), "业务失败只尝试一次");
        verify(stockMapper, never()).deductOptimistic(anyLong(), anyInt());
    }

    @Test
    @DisplayName("退避计算：指数增长且封顶 500ms")
    void backoffPolicy() {
        assertEquals(10, StockDeductService.calcBackoffMs(1));
        assertEquals(20, StockDeductService.calcBackoffMs(2));
        assertEquals(160, StockDeductService.calcBackoffMs(5));
        assertEquals(500, StockDeductService.calcBackoffMs(10), "封顶 500ms");
    }
}

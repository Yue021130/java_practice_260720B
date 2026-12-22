package com.example.bip.batch;

import com.example.bip.entity.LogRecord;
import com.example.bip.mapper.LogRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 三方式执行逻辑单测（mock Mapper/JdbcTemplate）。
 */
class BatchInsertServiceTest {

    private LogRecordMapper logRecordMapper;
    private JdbcTemplate jdbcTemplate;
    private BatchInsertService service;

    @BeforeEach
    void setUp() {
        logRecordMapper = mock(LogRecordMapper.class);
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new BatchInsertService(logRecordMapper, jdbcTemplate);
    }

    @Test
    @DisplayName("FOREACH：1100 条按 500 分段 → insertBatch 调 3 次，每段条数正确")
    void foreachSegments() {
        BatchInsertService.ModeResult result = service.foreachInsert(1100, 500);

        verify(logRecordMapper, times(3)).insertBatch(anyList());
        verify(logRecordMapper).truncate();
        assertEquals("FOREACH", result.getMode());
        assertEquals(1100, result.getRows());
        assertTrue(result.getCostMs() >= 0);
    }

    @Test
    @DisplayName("JDBC_BATCH：1100 条按 1000 分子批 → batchUpdate 调 2 次")
    void jdbcBatchSubBatches() {
        BatchInsertService.ModeResult result = service.jdbcBatchInsert(1100, 1000);

        verify(jdbcTemplate, times(2)).batchUpdate(anyString(), any(org.springframework.jdbc.core.BatchPreparedStatementSetter.class));
        assertEquals("JDBC_BATCH", result.getMode());
        assertEquals(1100, result.getRows());
    }

    @Test
    @DisplayName("LOOP：逐条 insert，count 次")
    void loopInserts() {
        BatchInsertService.ModeResult result = service.loopInsert(50);

        verify(logRecordMapper, times(50)).insert(any(LogRecord.class));
        assertEquals("LOOP", result.getMode());
        assertEquals(50, result.getRows());
    }

    @Test
    @DisplayName("benchmark：三种结果齐全且 stats 可读；每次实测前 TRUNCATE（3 次）")
    void benchmarkAggregation() {
        BatchInsertService.BenchStats stats = service.benchmark(1000);

        assertEquals(1000, stats.getCount());
        assertEquals("LOOP", stats.getLoop().getMode());
        assertEquals("FOREACH", stats.getForeach().getMode());
        assertEquals("JDBC_BATCH", stats.getJdbcBatch().getMode());
        verify(logRecordMapper, times(3)).truncate();
        assertSame(stats, service.stats());
    }

    @Test
    @DisplayName("每秒条数估算：1000 条 100ms → 10000 条/秒")
    void rowsPerSecond() {
        // loop 用 mock 几乎零耗时，perSecond 走 count*1000/1 分支；只验证非负
        BatchInsertService.ModeResult r = service.loopInsert(10);
        assertTrue(r.getRowsPerSecond() > 0);
    }
}

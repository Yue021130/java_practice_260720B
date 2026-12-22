package com.example.bip.batch;

import com.example.bip.entity.LogRecord;
import com.example.bip.mapper.LogRecordMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 批量插入三方式实测服务。
 *
 * <p>【本章最核心的一个参数】rewriteBatchedStatements：
 * MySQL 驱动默认 false——此时 JdbcTemplate.batchUpdate 只是
 * 「把逐条 execute 攒在客户端」，发送时仍是一条一条发，跟 LOOP
 * 一样慢；URL 加 rewriteBatchedStatements=true 后，驱动才把
 * batch 重写成多值 INSERT 一次发送。这就是「开了 batch 还是慢」
 * 的经典原因（yml 已配 true，注释对照）。</p>
 *
 * <p>事务粒度（分批提交取舍）：三种方式都在单事务里跑——
 * 全量单事务 redo log 集中、锁持有久、回滚粒度大；生产百万级
 * 可改每子批一个事务（回滚粒度=子批），代价是子批间无原子性。
 * 逐条自动提交 redo 最碎、往返最多，基本不用。</p>
 */
@Slf4j
@Service
public class BatchInsertService {

    private final LogRecordMapper logRecordMapper;
    private final JdbcTemplate jdbcTemplate;

    /** 最近一次三方式对比结果 */
    private volatile BenchStats lastStats;

    public BatchInsertService(LogRecordMapper logRecordMapper, JdbcTemplate jdbcTemplate) {
        this.logRecordMapper = logRecordMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    /** ① LOOP 逐条：N 次往返（反面教材） */
    public ModeResult loopInsert(int count) {
        prepareTable();
        List<LogRecord> rows = buildRows(count);
        long start = System.currentTimeMillis();
        for (LogRecord row : rows) {
            logRecordMapper.insert(row);
        }
        return result("LOOP", count, System.currentTimeMillis() - start);
    }

    /** ② FOREACH 大 SQL：每段一条多值 INSERT */
    public ModeResult foreachInsert(int count, int segmentSize) {
        prepareTable();
        List<LogRecord> rows = buildRows(count);
        long start = System.currentTimeMillis();
        int offset = 0;
        for (int seg : InsertSegmenter.segment(count, segmentSize)) {
            logRecordMapper.insertBatch(rows.subList(offset, offset + seg));
            offset += seg;
        }
        return result("FOREACH", count, System.currentTimeMillis() - start);
    }

    /**
     * ③ JDBC_BATCH 主角：batchUpdate + rewriteBatchedStatements=true。
     * 子批 1000 条一次 flushStatements——单事务内分批，平衡内存与
     * redo 压力；生产百万级可把子批边界升级为事务边界。
     */
    public ModeResult jdbcBatchInsert(int count, int subBatchSize) {
        prepareTable();
        List<LogRecord> rows = buildRows(count);
        long start = System.currentTimeMillis();
        int offset = 0;
        for (int seg : InsertSegmenter.segment(count, subBatchSize)) {
            batchInsertSegment(rows.subList(offset, offset + seg));
            offset += seg;
        }
        return result("JDBC_BATCH", count, System.currentTimeMillis() - start);
    }

    /** 顺序跑三种方式，返回对比 */
    public BenchStats benchmark(int count) {
        ModeResult loop = loopInsert(count);
        ModeResult foreach = foreachInsert(count, 500);
        ModeResult batch = jdbcBatchInsert(count, 1000);
        lastStats = new BenchStats(count, loop, foreach, batch);
        log.info("批量插入对比（{} 条）：LOOP {}ms / FOREACH {}ms / JDBC_BATCH {}ms",
                count, loop.getCostMs(), foreach.getCostMs(), batch.getCostMs());
        return lastStats;
    }

    public BenchStats stats() {
        return lastStats;
    }

    private void batchInsertSegment(List<LogRecord> segment) {
        jdbcTemplate.batchUpdate(
                "INSERT INTO log_record (content, create_time) VALUES (?, ?)",
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        ps.setString(1, segment.get(i).getContent());
                        ps.setObject(2, segment.get(i).getCreateTime());
                    }

                    @Override
                    public int getBatchSize() {
                        return segment.size();
                    }
                });
    }

    /** 实测前 TRUNCATE 对齐环境，保证三次对比同一起跑线 */
    private void prepareTable() {
        logRecordMapper.truncate();
    }

    private List<LogRecord> buildRows(int count) {
        List<LogRecord> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            LogRecord r = new LogRecord();
            r.setContent(UUID.randomUUID().toString().replace("-", ""));
            r.setCreateTime(LocalDateTime.now());
            rows.add(r);
        }
        return rows;
    }

    private ModeResult result(String mode, int count, long costMs) {
        long perSecond = costMs == 0 ? count * 1000L : count * 1000L / costMs;
        return new ModeResult(mode, count, costMs, perSecond);
    }

    @Value
    public static class ModeResult {
        String mode;
        int rows;
        long costMs;
        /** 每秒插入条数（估算） */
        long rowsPerSecond;
    }

    @Value
    public static class BenchStats {
        int count;
        ModeResult loop;
        ModeResult foreach;
        ModeResult jdbcBatch;
    }
}

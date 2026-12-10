package com.example.exp.export;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.exp.entity.Order;
import com.example.exp.mapper.OrderMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.cursor.Cursor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * 导出服务：三种方式正反对照（八股实证），stats 记录最近对比数据。
 *
 * <p>stream（主角）：Cursor 逐行拉取 + 逐行写响应流，内存恒定；
 * paged（中庸）：每页 1000 循环，深分页越翻越慢；
 * naive（反面）：全量 selectList，maxRows 保护防真 OOM。</p>
 */
@Slf4j
@Service
public class ExportService {

    /** 分页/全量方式的保护上限：防止反面教材真把内存打爆 */
    private static final int NAIVE_MAX_ROWS = 50_000;
    private static final int PAGE_SIZE = 1_000;
    /** 流式导出每处理 N 行 flush/采样一次 */
    private static final int FLUSH_INTERVAL = 500;

    private final OrderMapper orderMapper;

    /** 最近一次三种方式的导出统计（内存中保留一份供前端对比） */
    private volatile ExportRecord lastStream;
    private volatile ExportRecord lastPaged;
    private volatile ExportRecord lastNaive;

    public ExportService(OrderMapper orderMapper) {
        this.orderMapper = orderMapper;
    }

    // ==================== 主角：游标流式导出 ====================

    /**
     * 游标流式导出到输出流。
     *
     * <p>@Transactional 必须加：Cursor 依赖连接存活，方法返回前连接不能
     * 归还连接池。代价是长事务——客户端下载慢时连接被占用久
     * （背压的隐性成本），见八股 ④。</p>
     */
    @Transactional(readOnly = true)
    public ExportRecord streamExport(OutputStream out) throws IOException {
        MemoryObserver memory = new MemoryObserver();
        memory.mark();
        long start = System.currentTimeMillis();
        long rows = 0;

        try (CsvWriter csv = new CsvWriter(out);
             Cursor<Order> cursor = orderMapper.streamAll()) {
            csv.writeHeader(Arrays.asList("ID", "订单号", "用户名", "金额", "状态", "创建时间"));
            for (Order order : cursor) {
                csv.writeRow(toRow(order));
                rows++;
                if (rows % FLUSH_INTERVAL == 0) {
                    csv.flush();
                    memory.sample();
                }
            }
            csv.flush();
        }
        memory.sample();
        lastStream = new ExportRecord("stream", rows,
                System.currentTimeMillis() - start, memory.peakDeltaMb());
        log.info("流式导出完成：{} 行，{}ms，峰值内存增量 {}MB",
                rows, lastStream.getCostMs(), lastStream.getPeakMb());
        return lastStream;
    }

    // ==================== 对照一：分页循环导出 ====================

    public ExportRecord pagedExport(OutputStream out) throws IOException {
        MemoryObserver memory = new MemoryObserver();
        memory.mark();
        long start = System.currentTimeMillis();
        long rows = 0;

        try (CsvWriter csv = new CsvWriter(out)) {
            csv.writeHeader(Arrays.asList("ID", "订单号", "用户名", "金额", "状态", "创建时间"));
            long pageNo = 1;
            while (true) {
                long pageStart = System.currentTimeMillis();
                Page<Order> page = orderMapper.selectPage(new Page<>(pageNo, PAGE_SIZE),
                        new LambdaQueryWrapper<Order>().orderByAsc(Order::getId));
                List<Order> records = page.getRecords();
                if (records.isEmpty()) {
                    break;
                }
                for (Order order : records) {
                    csv.writeRow(toRow(order));
                    rows++;
                }
                csv.flush();
                memory.sample();
                // 深分页的耗时递增在这里可见：OFFSET 越大扫描越多
                log.info("分页导出：第 {} 页 {} 行，本页耗时 {}ms（累计 {} 行）",
                        pageNo, records.size(), System.currentTimeMillis() - pageStart, rows);
                pageNo++;
            }
        }
        lastPaged = new ExportRecord("paged", rows,
                System.currentTimeMillis() - start, memory.peakDeltaMb());
        return lastPaged;
    }

    // ==================== 对照二：全量加载导出（反面教材） ====================

    public ExportRecord naiveExport(OutputStream out) throws IOException {
        MemoryObserver memory = new MemoryObserver();
        memory.mark();
        long start = System.currentTimeMillis();

        // 保护：超过上限直接拒绝——这是「反面教材」与「生产事故」的区别
        Long total = orderMapper.selectCount(null);
        if (total == null || total > NAIVE_MAX_ROWS) {
            throw new IllegalStateException("全量导出行数 " + total + " 超过保护上限 "
                    + NAIVE_MAX_ROWS + "，请使用游标流式导出（/api/export/stream）");
        }

        List<Order> all = orderMapper.selectList(
                new LambdaQueryWrapper<Order>().orderByAsc(Order::getId));
        memory.sample(); // 全量已进内存，峰值就在这里

        long rows = 0;
        try (CsvWriter csv = new CsvWriter(out)) {
            csv.writeHeader(Arrays.asList("ID", "订单号", "用户名", "金额", "状态", "创建时间"));
            for (Order order : all) {
                csv.writeRow(toRow(order));
                rows++;
            }
        }
        lastNaive = new ExportRecord("naive", rows,
                System.currentTimeMillis() - start, memory.peakDeltaMb());
        return lastNaive;
    }

    // ==================== 测试数据生成（分批插入） ====================

    /**
     * 分批生成测试数据，progress 回调上报进度（供前端进度条轮询）。
     *
     * @param total    总条数
     * @param username 下单用户
     * @param progress (已插入数) -> void
     */
    public int generate(int total, String username, Consumer<Integer> progress) {
        AtomicInteger inserted = new AtomicInteger();
        int batchSize = 1_000;
        for (int start = 0; start < total; start += batchSize) {
            int count = Math.min(batchSize, total - start);
            List<Order> batch = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Order order = new Order();
                order.setOrderNo("GEN" + System.currentTimeMillis() + String.format("%06d", start + i));
                order.setUsername(username);
                order.setAmount(BigDecimal.valueOf(10 + Math.random() * 990).setScale(2, BigDecimal.ROUND_HALF_UP));
                order.setStatus(Math.random() < 0.9 ? 1 : 0);
                order.setCreateTime(LocalDateTime.now());
                batch.add(order);
            }
            orderMapper.insertBatch(batch);
            inserted.addAndGet(count);
            if (progress != null) {
                progress.accept(inserted.get());
            }
        }
        return inserted.get();
    }

    // ==================== 对比统计 ====================

    /** 最近一次三种方式的导出记录 */
    @Value
    public static class ExportRecord {
        String mode;
        long rows;
        long costMs;
        double peakMb;
    }

    public ExportStats stats() {
        return new ExportStats(lastStream, lastPaged, lastNaive);
    }

    @Value
    public static class ExportStats {
        ExportRecord stream;
        ExportRecord paged;
        ExportRecord naive;
    }

    private List<String> toRow(Order order) {
        return Arrays.asList(
                String.valueOf(order.getId()),
                order.getOrderNo(),
                order.getUsername(),
                order.getAmount() == null ? "" : order.getAmount().toPlainString(),
                order.getStatus() == null ? "" : (order.getStatus() == 1 ? "正常" : "取消"),
                order.getCreateTime() == null ? "" : order.getCreateTime().toString());
    }
}

package com.example.bps.push;

import com.example.bps.entity.PushRecord;
import com.example.bps.entity.PushUser;
import com.example.bps.mapper.PushRecordMapper;
import com.example.bps.mapper.PushUserMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * 批量推送引擎：分片 + 有界线程池（背压）+ 限速，对照 naive 全量加载。
 *
 * <p>内存预算（八股核心）：任意时刻堆内驻留 = 当前片（1000 条用户）
 * + 在途片（线程池容量 × 片大小）+ 结果批量缓冲（500 条）——
 * 全部为 O(配置)，与总量 100 万还是 1 个亿无关。naive 方式是
 * O(总量)，100 万用户对象轻松吃掉数百 MB。</p>
 *
 * <p>背压：线程池队列有界（200 片）+ CallerRunsPolicy——
 * 下游慢/处理慢时，提交线程自己跑，天然降速而不是堆内存。</p>
 */
@Slf4j
@Service
public class PushService {

    /** 结果落库批量缓冲大小 */
    private static final int RECORD_FLUSH_SIZE = 500;

    private final PushUserMapper userMapper;
    private final PushRecordMapper recordMapper;
    private final PushProgress progress;

    private final ThreadPoolTaskExecutor shardExecutor;

    public PushService(PushUserMapper userMapper,
                       PushRecordMapper recordMapper,
                       PushProgress progress) {
        this.userMapper = userMapper;
        this.recordMapper = recordMapper;
        this.progress = progress;

        shardExecutor = new ThreadPoolTaskExecutor();
        shardExecutor.setCorePoolSize(4);
        shardExecutor.setMaxPoolSize(8);
        shardExecutor.setQueueCapacity(200);              // 有界：背压的关键
        shardExecutor.setThreadNamePrefix("push-shard-");
        shardExecutor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        shardExecutor.setWaitForTasksToCompleteOnShutdown(true);
        shardExecutor.setAwaitTerminationSeconds(60);
        shardExecutor.initialize();
    }

    /**
     * 分片推送（推荐）：范围切片 + 逐片加载 + 并发处理。
     *
     * @param title      消息标题
     * @param shardSize  片大小（id 跨度）
     * @param rateLimit  每工作线程每秒限速（0=不限）
     */
    public String pushSharded(String title, long shardSize, int rateLimit) {
        Long min = userMapper.minId();
        Long max = userMapper.maxId();
        if (min == null || max == null) {
            throw new IllegalStateException("没有推送目标用户，请先生成用户数据");
        }
        List<ShardPlanner.Shard> shards = ShardPlanner.plan(min, max, shardSize);
        String taskId = "push-" + System.currentTimeMillis();
        long total = max - min + 1;
        progress.begin(taskId, total);

        for (ShardPlanner.Shard shard : shards) {
            RateLimiter limiter = new RateLimiter(rateLimit);
            shardExecutor.submit(() -> processShard(taskId, title, shard, limiter));
        }
        return taskId;
    }

    /** 反面教材：全量加载到 List 再逐个处理——内存 O(总量) */
    public NaiveResult pushNaive(String title, long cap) {
        long before = usedMemoryMb();
        long start = System.currentTimeMillis();
        List<PushUser> all = userMapper.selectList(null);
        long loaded = usedMemoryMb();
        if (all.size() > cap) {
            // 保护：演示环境不真把内存打爆
            return new NaiveResult(all.size(), 0,
                    System.currentTimeMillis() - start,
                    loaded - before, "超过保护上限 " + cap + "，未执行推送——这就是内存爆炸现场");
        }
        AtomicInteger ok = new AtomicInteger();
        for (PushUser user : all) {
            try {
                doSend(user, title);
                ok.incrementAndGet();
            } catch (Exception ignored) {
                // 演示：忽略失败
            }
        }
        return new NaiveResult(all.size(), ok.get(),
                System.currentTimeMillis() - start, loaded - before, "完成");
    }

    private void processShard(String taskId, String title, ShardPlanner.Shard shard, RateLimiter limiter) {
        List<PushUser> users = userMapper.selectShard(shard.getFromId(), shard.getToId());
        List<PushRecord> buffer = new ArrayList<>(RECORD_FLUSH_SIZE);
        long ok = 0;
        long fail = 0;
        for (PushUser user : users) {
            limiter.take();   // 限速：保护下游
            try {
                doSend(user, title);
                ok++;
                buffer.add(record(taskId, user, title, 1, "送达"));
            } catch (Exception e) {
                fail++;
                buffer.add(record(taskId, user, title, 0, e.getMessage()));
            }
            if (buffer.size() >= RECORD_FLUSH_SIZE) {
                recordMapper.insertBatch(buffer);
                buffer.clear();
            }
            progress.markPushed(ok);
            progress.markFailed(fail);
        }
        if (!buffer.isEmpty()) {
            recordMapper.insertBatch(buffer);
        }
        // 内存观测：每片处理完采样一次（演示意义，生产见 Micrometer）
        progress.recordMemory(usedMemoryMb());
        log.info("分片 {}/{} [{}-{}] 完成：成功 {} 失败 {}", shard.getIndex() + 1,
                shard.getTotal(), shard.getFromId(), shard.getToId(), ok, fail);
        if (progress.snapshot().getPushed() + progress.snapshot().getFailed()
                >= progress.snapshot().getTotal()) {
            progress.finish();
        }
    }

    /** 模拟发送：随机 2% 失败演示失败路径 */
    private void doSend(PushUser user, String title) {
        if (Math.random() < 0.02) {
            throw new IllegalStateException("模拟网关超时: " + user.getUsername());
        }
        try {
            TimeUnit.MILLISECONDS.sleep(1); // 模拟网络开销
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private PushRecord record(String taskId, PushUser user, String title, int success, String message) {
        PushRecord r = new PushRecord();
        r.setTaskId(taskId);
        r.setUserId(user.getId());
        r.setTitle(title);
        r.setSuccess(success);
        r.setMessage(message);
        r.setCreateTime(LocalDateTime.now());
        return r;
    }

    public PushProgress.Snapshot progress() {
        return progress.snapshot();
    }

    /** 生成测试用户（分批插入，供推送目标） */
    public int generateUsers(int count, Consumer<Integer> progressCallback) {
        String[] channels = {"APP", "SMS", "MAIL"};
        int batchSize = 1_000;
        int inserted = 0;
        for (int start = 0; start < count; start += batchSize) {
            int n = Math.min(batchSize, count - start);
            List<PushUser> batch = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                PushUser u = new PushUser();
                u.setUsername("user" + (start + i));
                u.setChannel(channels[(start + i) % channels.length]);
                u.setCreateTime(LocalDateTime.now());
                batch.add(u);
            }
            userMapper.insertBatch(batch);
            inserted += n;
            if (progressCallback != null) {
                progressCallback.accept(inserted);
            }
        }
        return inserted;
    }

    private static long usedMemoryMb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) / 1024 / 1024;
    }

    @Value
    public static class NaiveResult {
        long loadedUsers;
        long pushed;
        long costMs;
        double memoryDeltaMb;
        String message;
    }
}

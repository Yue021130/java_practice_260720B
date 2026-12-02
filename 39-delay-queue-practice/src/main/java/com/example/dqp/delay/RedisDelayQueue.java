package com.example.dqp.delay;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Redis ZSET 延迟队列：生产 + 原子抢单消费。
 *
 * <p>结构：key=delay:order，member=orderId，score=到期时间戳（毫秒）。</p>
 *
 * <p>消费为什么必须用 Lua：「查出到期集合」和「从集合删除」是两步，
 * 非原子实现下多个实例/线程会查到同一批数据然后重复取消同一订单。
 * Lua 脚本把 ZRANGEBYSCORE + 循环 ZREM 放进一个原子操作，
 * ZREM 返回 1 才说明是本实例抢到了该消息——这是多实例部署
 * 防重复消费的底线。</p>
 */
@Slf4j
@Component
public class RedisDelayQueue {

    public static final String QUEUE_KEY = "delay:order";

    /**
     * 原子抢单脚本：
     * 1. ZRANGEBYSCORE 查出已到期的前 batch 个 member；
     * 2. 逐个 ZREM，只有删成功的（返回值 1）才计入结果；
     * 3. 返回本实例实际抢到的 orderId 列表。
     * KEYS[1]=队列 key，ARGV[1]=当前时间戳，ARGV[2]=批次大小
     */
    public static final String GRAB_LUA =
            "local expired = redis.call('ZRANGEBYSCORE', KEYS[1], 0, ARGV[1], 'LIMIT', 0, ARGV[2]) " +
            "local grabbed = {} " +
            "for i, member in ipairs(expired) do " +
            "    if redis.call('ZREM', KEYS[1], member) == 1 then " +
            "        table.insert(grabbed, member) " +
            "    end " +
            "end " +
            "return grabbed";

    private final StringRedisTemplate redisTemplate;

    public RedisDelayQueue(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** 生产：订单进入延迟队列，score=到期时间戳 */
    public void produce(Long orderId, long delayMillis) {
        long cancelAt = System.currentTimeMillis() + delayMillis;
        redisTemplate.opsForZSet().add(QUEUE_KEY, String.valueOf(orderId), cancelAt);
        log.info("订单 [{}] 已入延迟队列，{}ms 后到期", orderId, delayMillis);
    }

    /** 原子抢单：返回本实例抢到的到期 orderId（可能为空列表） */
    public List<Long> grabExpired(int batchSize) {
        DefaultRedisScript<List> script = new DefaultRedisScript<>(GRAB_LUA, List.class);
        List<?> raw = redisTemplate.execute(script,
                Collections.singletonList(QUEUE_KEY),
                String.valueOf(System.currentTimeMillis()), String.valueOf(batchSize));
        if (raw == null) {
            return Collections.emptyList();
        }
        return raw.stream()
                .map(m -> Long.valueOf(String.valueOf(m)))
                .collect(Collectors.toList());
    }

    /** 监控：待消费消息数（ZCARD） */
    public long pendingCount() {
        Long count = redisTemplate.opsForZSet().zCard(QUEUE_KEY);
        return count == null ? 0 : count;
    }
}

package com.example.dqp.delay;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.dqp.entity.Order;
import com.example.dqp.mapper.OrderMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 兜底补偿扫描：每 5 分钟查一次数据库，
 * 把「待支付且已过 expireAt」的订单直接取消。
 *
 * <p>为什么需要它（八股）：延迟队列不是事实源——Redis 故障、
 * 消息丢失、消费长期暂停都会让订单卡在待支付。DB 兜底扫描保证
 * 最终一致性：任何情况下订单都不会永远待支付。代价是精度下降
 * （最坏多等一个扫描周期），所以正常路径靠 ZSET 秒级取消，
 * 补偿只兜底线。</p>
 */
@Slf4j
@Component
public class CompensationScanner {

    private final OrderMapper orderMapper;

    public CompensationScanner(OrderMapper orderMapper) {
        this.orderMapper = orderMapper;
    }

    @Scheduled(cron = "0 0/5 * * * ?")
    public void scan() {
        LocalDateTime now = LocalDateTime.now();
        List<Order> expired = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, OrderStatus.PENDING_PAY)
                .lt(Order::getExpireAt, now));
        for (Order order : expired) {
            int updated = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getId, order.getId())
                    .eq(Order::getStatus, OrderStatus.PENDING_PAY)
                    .set(Order::getStatus, OrderStatus.CANCELLED));
            if (updated == 1) {
                log.info("兜底补偿：订单 [{}] 已超时未支付，强制取消", order.getId());
            }
        }
    }
}

package com.example.dqp.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.dqp.common.BusinessException;
import com.example.dqp.delay.OrderStatus;
import com.example.dqp.delay.RedisDelayQueue;
import com.example.dqp.dto.OrderSaveDTO;
import com.example.dqp.dto.OrderVO;
import com.example.dqp.entity.Order;
import com.example.dqp.mapper.OrderMapper;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 订单 Service：创建（落库 + 入延迟队列）、支付（条件 update 状态机）、
 * 超时取消（cancelIfPending，供延迟队列消费者/补偿扫描调用）、分页与详情。
 *
 * <p>八股：为什么支付/取消都要"条件 update"而不是"先查后改"？——
 * 查改分离在并发下会丢失更新（两个线程都读到 PENDING_PAY 然后各自改），
 * 而 update ... where status='PENDING_PAY' 把状态流转收敛成单条原子 SQL，
 *  affectedRows=1 才算流转成功，天然幂等且防并发覆盖。</p>
 */
@Service
public class OrderService {

    private final OrderMapper orderMapper;
    private final RedisDelayQueue redisDelayQueue;

    public OrderService(OrderMapper orderMapper, RedisDelayQueue redisDelayQueue) {
        this.orderMapper = orderMapper;
        this.redisDelayQueue = redisDelayQueue;
    }

    /**
     * 创建订单：先落库再入队，DB 是事实源。
     *
     * <p>顺序不能反——先入队后落库若进程在两者之间宕机，队列里就有一条永远
     * 找不到订单的脏消息（消费时查不到记录只能丢弃，靠日志告警兜底）；
     * 先落库后入队，极端情况下消息丢了还有 expire_at 索引的补偿扫描兜底，
     * 宁可重复取消也不能漏取消。</p>
     */
    public OrderVO create(OrderSaveDTO dto, String username) {
        // 演示延迟：默认 30 秒，方便本地看到超时取消效果；生产传 1800（30 分钟）
        int delay = dto.getDelaySeconds() != null ? dto.getDelaySeconds() : 30;

        Order order = new Order();
        order.setOrderNo(dto.getOrderNo());
        order.setAmount(dto.getAmount());
        order.setStatus(OrderStatus.PENDING_PAY);
        order.setUsername(username);
        order.setExpireAt(LocalDateTime.now().plusSeconds(delay));
        order.setCreateTime(LocalDateTime.now());
        orderMapper.insert(order);

        // score = 到期时间戳，到期后由消费者 grabExpired 抢出并触发取消
        redisDelayQueue.produce(order.getId(), delay * 1000L);

        OrderVO vo = new OrderVO();
        BeanUtils.copyProperties(order, vo);
        return vo;
    }

    /**
     * 支付：PENDING_PAY → PAID。
     *
     * <p>条件 update 是幂等/防并发支付覆盖的关键：只有当前仍是待支付的订单
     * 才会被更新；重复点击支付、支付请求与取消任务并发时，只有一个请求
     * affectedRows=1，其余拿到 0 直接报错，不会出现"取消了又被支付"的脏状态。</p>
     */
    public void pay(Long id) {
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, id)
                .eq(Order::getStatus, OrderStatus.PENDING_PAY)
                .set(Order::getStatus, OrderStatus.PAID)
                .set(Order::getPayTime, LocalDateTime.now()));
        if (rows == 0) {
            throw new BusinessException("订单不存在或状态不允许支付（可能已取消/已支付）");
        }
    }

    /**
     * 到期取消：PENDING_PAY → CANCELLED，返回是否流转成功。
     *
     * <p>延迟队列可能重复投递（消费后未 ACK 宕机重投），多实例部署时也可能
     * 两个消费者同时抢到同一条，但条件 update 保证只有一个线程能流转成功，
     * 天然幂等——失败方直接返回 false，业务无副作用。</p>
     */
    public boolean cancelIfPending(Long id) {
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getId, id)
                .eq(Order::getStatus, OrderStatus.PENDING_PAY)
                .set(Order::getStatus, OrderStatus.CANCELLED));
        return rows > 0;
    }

    /**
     * 分页查询：orderNo 模糊、status 精确，按 id 倒序（新订单在前）。
     */
    public Page<Order> page(long current, long size, String orderNo, String status) {
        return orderMapper.selectPage(new Page<>(current, size), new LambdaQueryWrapper<Order>()
                .like(orderNo != null && !orderNo.isEmpty(), Order::getOrderNo, orderNo)
                .eq(status != null && !status.isEmpty(), Order::getStatus, status)
                .orderByDesc(Order::getId));
    }

    /**
     * 订单详情。
     */
    public Order detail(Long id) {
        Order order = orderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("订单不存在");
        }
        return order;
    }
}

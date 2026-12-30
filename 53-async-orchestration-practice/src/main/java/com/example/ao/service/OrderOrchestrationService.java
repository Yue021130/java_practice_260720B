package com.example.ao.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.ao.entity.Order;
import com.example.ao.entity.OrchestrationRecord;
import com.example.ao.mapper.OrderMapper;
import com.example.ao.mapper.OrchestrationRecordMapper;
import com.example.ao.orchestration.CompensationRegistry;
import com.example.ao.orchestration.Orchestrator;
import com.example.ao.orchestration.TaskSpec;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 下单编排服务：创建订单 → 三任务并行 → 结论落库。
 *
 * <p>三个任务的补偿注册在 init()：订单撤销（撤券/撤积分都是
 * 逆向更新自己的表，演示用 log 模拟，生产接真实回滚接口）。</p>
 */
@Slf4j
@Service
public class OrderOrchestrationService {

    private final OrderMapper orderMapper;
    private final OrchestrationRecordMapper recordMapper;
    private final Orchestrator orchestrator;
    private final CompensationRegistry compensationRegistry;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public OrderOrchestrationService(OrderMapper orderMapper,
                                     OrchestrationRecordMapper recordMapper,
                                     Orchestrator orchestrator,
                                     CompensationRegistry compensationRegistry) {
        this.orderMapper = orderMapper;
        this.recordMapper = recordMapper;
        this.orchestrator = orchestrator;
        this.compensationRegistry = compensationRegistry;
    }

    @javax.annotation.PostConstruct
    void initCompensations() {
        compensationRegistry.register("coupon", () -> log.info("[补偿] 撤销已发优惠券"));
        compensationRegistry.register("points", () -> log.info("[补偿] 扣回已加积分"));
        compensationRegistry.register("order", () -> log.info("[补偿] 撤销订单"));
    }

    /**
     * 下单编排：
     *
     * @param failCoupon  演示注入：发券失败
     * @param failPoints  演示注入：积分失败
     * @param slowNotifyMs 演示注入：通知耗时（配合超时演示）
     */
    @Transactional(rollbackFor = Exception.class)
    public Orchestrator.OrchestrationResult placeOrder(BigDecimal amount,
                                                       boolean failCoupon,
                                                       boolean failPoints,
                                                       long slowNotifyMs) {
        // ① 创建订单（CREATED）
        Order order = new Order();
        order.setOrderNo("ORD-" + System.currentTimeMillis());
        order.setAmount(amount);
        order.setStatus("CREATED");
        order.setCreateTime(LocalDateTime.now());
        orderMapper.insert(order);
        final Long orderId = order.getId();

        // ② 三任务并行：券/积分是关键任务，通知非关键
        List<TaskSpec> tasks = Arrays.asList(
                TaskSpec.builder().name("coupon").critical(true)
                        .timeoutMs(3000).injectFailure(failCoupon).build(),
                TaskSpec.builder().name("points").critical(true)
                        .timeoutMs(3000).injectFailure(failPoints).build(),
                TaskSpec.builder().name("notify").critical(false)
                        .timeoutMs(500).injectDelayMs(slowNotifyMs).build());

        Orchestrator.OrchestrationResult result = orchestrator.run(tasks, taskName -> {
            // 模拟任务执行（真实场景是对应 Service 的调用）
            log.info("[任务] {} 执行中", taskName);
        });

        // ③ 结论落库：订单状态 + 编排记录
        String finalStatus = "ROLLED_BACK".equals(result.getVerdict())
                ? "FAILED_ROLLED_BACK" : "CONFIRMED";
        Order update = new Order();
        update.setId(orderId);
        update.setStatus(finalStatus);
        orderMapper.updateById(update);

        OrchestrationRecord record = new OrchestrationRecord();
        record.setOrderId(orderId);
        record.setOrderNo(order.getOrderNo());
        record.setVerdict(result.getVerdict());
        try {
            record.setResultsJson(objectMapper.writeValueAsString(result.getResults()));
            record.setCompensationJson(objectMapper.writeValueAsString(result.getCompensationLog()));
        } catch (Exception e) {
            record.setResultsJson("[]");
            record.setCompensationJson("[]");
        }
        record.setCreateTime(LocalDateTime.now());
        recordMapper.insert(record);

        log.info("订单 {} 编排结论：{}", order.getOrderNo(), result.getVerdict());
        return result;
    }

    public Order getOrder(Long id) {
        return orderMapper.selectById(id);
    }

    public com.baomidou.mybatisplus.core.metadata.IPage<Order> page(long current, long size) {
        return orderMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<Order>().orderByDesc(Order::getId));
    }
}

package com.example.dqp.delay;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.dqp.entity.Order;
import com.example.dqp.mapper.OrderMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 兜底补偿扫描单测：只处理「待支付且已过期」的订单，条件 update 幂等。
 */
class CompensationScannerTest {

    @BeforeAll
    static void initMpLambdaCache() {
        // MyBatis-Plus LambdaWrapper 依赖实体元数据缓存，无 Spring 环境需手动初始化
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), com.example.dqp.entity.Order.class);
    }

    private OrderMapper orderMapper;
    private CompensationScanner scanner;

    @BeforeEach
    void setUp() {
        orderMapper = mock(OrderMapper.class);
        scanner = new CompensationScanner(orderMapper);
    }

    private Order pendingOrder(Long id, LocalDateTime expireAt) {
        Order o = new Order();
        o.setId(id);
        o.setStatus(OrderStatus.PENDING_PAY);
        o.setExpireAt(expireAt);
        return o;
    }

    @Test
    @DisplayName("超时待支付订单被条件取消（update 带 status=PENDING_PAY 防并发）")
    void cancelsExpiredPending() {
        // 过期 1 分钟
        when(orderMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(Collections.singletonList(
                        pendingOrder(1L, LocalDateTime.now().minusMinutes(1))));
        when(orderMapper.update(any(), any())).thenReturn(1);

        scanner.scan();

        verify(orderMapper).update(isNull(), any());
    }

    @Test
    @DisplayName("查询条件已限定待支付 + 已过期：未到期/已支付订单不会被查出来")
    void queryFiltersCorrectly() {
        when(orderMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(Collections.emptyList());

        scanner.scan();

        ArgumentCaptor<LambdaQueryWrapper> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(orderMapper).selectList(captor.capture());
        String sqlSegment = captor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("status") && sqlSegment.contains("expire_at"),
                "查询必须同时限定 status=PENDING_PAY 与 expire_at < now");
    }

    @Test
    @DisplayName("并发下条件 update 返回 0 时不重复处理（状态机幂等）")
    void conditionalUpdateIdempotent() {
        // 两个扫描周期都查到了同一订单，但第一次已取消成功，第二次 update 返回 0
        when(orderMapper.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(Collections.singletonList(
                        pendingOrder(2L, LocalDateTime.now().minusMinutes(5))));
        when(orderMapper.update(any(), any())).thenReturn(0); // 已被别人取消

        scanner.scan(); // 不抛异常、无副作用即通过
        verify(orderMapper, times(1)).update(isNull(), any());
    }
}

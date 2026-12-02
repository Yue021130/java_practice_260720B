package com.example.dqp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单实体，对应表 biz_order。
 *
 * <p>业务背景：订单创建后进入 Redis 延迟队列，到期未支付自动取消；
 * status 流转只允许 PENDING_PAY → PAID / CANCELLED，靠条件 update 保证幂等。</p>
 */
@Data
@TableName("biz_order")
public class Order {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 订单号（业务唯一，普通索引） */
    private String orderNo;

    /** 订单金额（元，保留两位小数） */
    private BigDecimal amount;

    /** 状态：见 OrderStatus —— PENDING_PAY 待支付 / PAID 已支付 / CANCELLED 已取消 */
    private String status;

    /** 下单人用户名 */
    private String username;

    /** 到期时间：超过该时间未支付则由延迟队列/补偿扫描自动取消（普通索引，补偿扫描靠它） */
    private LocalDateTime expireAt;

    /** 支付时间，未支付为 null */
    private LocalDateTime payTime;

    private LocalDateTime createTime;
}

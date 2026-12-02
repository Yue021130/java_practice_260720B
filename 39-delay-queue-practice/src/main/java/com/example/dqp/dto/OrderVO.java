package com.example.dqp.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单出参：全字段返回，方便前端展示倒计时与状态流转。
 */
@Data
public class OrderVO implements Serializable {

    private Long id;

    private String orderNo;

    private BigDecimal amount;

    /** 状态：PENDING_PAY 待支付 / PAID 已支付 / CANCELLED 已取消 */
    private String status;

    private String username;

    /** 到期时间：超过未支付自动取消 */
    private LocalDateTime expireAt;

    private LocalDateTime payTime;

    private LocalDateTime createTime;
}

package com.example.ao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单：编排的主对象，状态机 CREATED → CONFIRMED / FAILED_ROLLED_BACK。
 */
@Data
@TableName("biz_order")
public class Order {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private BigDecimal amount;

    /** CREATED / CONFIRMED / FAILED_ROLLED_BACK */
    private String status;

    private LocalDateTime createTime;
}

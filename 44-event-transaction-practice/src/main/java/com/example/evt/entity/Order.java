package com.example.evt.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单实体：矩阵实验里「主事务是否回滚」的观测对象。
 */
@Data
@TableName("biz_order")
public class Order {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 唯一标记：每次触发一个 orderNo，回滚与否按它查 */
    private String orderNo;

    private String username;

    private BigDecimal amount;

    private LocalDateTime createTime;
}

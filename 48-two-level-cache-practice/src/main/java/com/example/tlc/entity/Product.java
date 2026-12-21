package com.example.tlc.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品：二级缓存的业务载体（读多写少）。
 */
@Data
@TableName("biz_product")
public class Product {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String name;

    private BigDecimal price;

    /** 访问次数：热度 TopN 与预热选品的依据 */
    private Long viewCount;

    private LocalDateTime createTime;
}

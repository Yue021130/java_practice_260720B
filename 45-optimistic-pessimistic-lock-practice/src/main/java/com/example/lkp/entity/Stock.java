package com.example.lkp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商品库存：丢更新问题的观测对象。
 *
 * <p>@Version 标注乐观锁字段；插件拦截时自动参与 UPDATE 条件。</p>
 */
@Data
@TableName("stock")
public class Stock {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String productName;

    /** 库存件数 */
    private Integer stock;

    /** 乐观锁版本号（每次成功更新 +1） */
    @Version
    private Integer version;

    private LocalDateTime updateTime;
}

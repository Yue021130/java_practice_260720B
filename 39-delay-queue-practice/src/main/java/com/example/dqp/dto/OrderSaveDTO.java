package com.example.dqp.dto;

import lombok.Data;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 创建订单入参。
 */
@Data
public class OrderSaveDTO implements Serializable {

    @NotBlank(message = "订单号不能为空")
    private String orderNo;

    @NotNull(message = "订单金额不能为空")
    @DecimalMin(value = "0.01", message = "订单金额不能小于 0.01")
    private BigDecimal amount;

    /**
     * 演示用的延迟秒数（可空）：不传默认 30 秒，方便本地演示超时自动取消；
     * 生产环境传 1800（30 分钟），与真实业务一致。
     */
    private Integer delaySeconds;
}

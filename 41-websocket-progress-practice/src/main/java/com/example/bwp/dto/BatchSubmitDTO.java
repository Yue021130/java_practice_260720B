package com.example.bwp.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 批量任务提交入参。
 */
@Data
public class BatchSubmitDTO implements Serializable {

    @NotBlank(message = "任务类型不能为空")
    private String batchType;

    @NotNull(message = "总条数不能为空")
    @Min(value = 1, message = "总条数至少为 1")
    @Max(value = 5000, message = "总条数最多为 5000")
    private Integer total;

    @Min(value = 10, message = "单条模拟耗时至少为 10ms")
    @Max(value = 5000, message = "单条模拟耗时最多为 5000ms")
    private Integer perItemMs = 100;

    @Min(value = 0, message = "失败率（千分比）不能为负")
    @Max(value = 200, message = "失败率（千分比）最大为 200")
    private Integer failRatePermille = 0;
}

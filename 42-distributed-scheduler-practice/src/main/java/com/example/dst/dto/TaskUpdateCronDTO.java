package com.example.dst.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;

/**
 * 动态 Cron 更新入参。
 */
@Data
public class TaskUpdateCronDTO {

    @NotBlank(message = "cron 表达式不能为空")
    @Pattern(regexp = "^[0-9*/,\\-?#LW ]+$", message = "cron 表达式含非法字符")
    private String cronExpression;
}

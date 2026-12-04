package com.example.tam.dto;

import lombok.Data;

import javax.validation.constraints.Pattern;
import java.io.Serializable;

/**
 * 手动触发告警测试入参。
 */
@Data
public class AlertTestDTO implements Serializable {

    /** 任务名，默认 manual-test（表示非定时任务触发的手动测试） */
    private String taskName = "manual-test";

    /** 告警内容，可为空 */
    private String content;

    /** 告警级别，只能是 INFO / WARN / ERROR */
    @Pattern(regexp = "INFO|WARN|ERROR", message = "level 只能是 INFO / WARN / ERROR")
    private String level = "INFO";
}

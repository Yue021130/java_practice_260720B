package com.example.bwp.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 批量任务出参：落库的最终事实，供历史任务分页/详情展示。
 */
@Data
public class BatchTaskVO implements Serializable {

    private Long id;

    private String batchType;

    private String status;

    private Integer total;

    private Integer success;

    private Integer failed;

    private String username;

    private LocalDateTime createTime;

    private LocalDateTime finishTime;
}

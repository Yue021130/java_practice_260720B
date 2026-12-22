package com.example.bip.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 日志记录：批量插入的载体（随机内容模拟真实行宽）。
 */
@Data
@TableName("log_record")
public class LogRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String content;

    private LocalDateTime createTime;
}

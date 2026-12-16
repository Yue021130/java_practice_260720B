package com.example.bps.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 推送目标用户。
 */
@Data
@TableName("push_user")
public class PushUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    /** 推送通道：APP / SMS / MAIL */
    private String channel;

    private LocalDateTime createTime;
}

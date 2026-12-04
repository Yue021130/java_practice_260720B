package com.example.tam.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 告警通道状态出参。
 */
@Data
public class ChannelVO implements Serializable {

    /** 通道名（对应 AlertChannel.channelName()） */
    private String name;

    /** 状态说明：已配置时为配置说明（如 "已配置 webhook"），未配置时为排查提示 */
    private String enabled;

    public ChannelVO() {
    }

    public ChannelVO(String name, String enabled) {
        this.name = name;
        this.enabled = enabled;
    }
}

package com.example.sal.alert;

/**
 * 告警通道接口（与 40 章同模式：接口化，新增通道只加实现类）。
 */
public interface AlertChannel {

    String channelName();

    boolean isEnabled();

    /** 内部全 catch：单通道失败不影响其他通道 */
    ChannelResult send(AlertMessage message);
}

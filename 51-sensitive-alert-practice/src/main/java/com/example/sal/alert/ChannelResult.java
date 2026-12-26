package com.example.sal.alert;

import lombok.Value;

/**
 * 单通道发送结果。
 */
@Value
public class ChannelResult {
    String channel;
    boolean success;
    String error;

    public static ChannelResult ok(String channel) {
        return new ChannelResult(channel, true, null);
    }

    public static ChannelResult fail(String channel, String error) {
        return new ChannelResult(channel, false, error);
    }
}

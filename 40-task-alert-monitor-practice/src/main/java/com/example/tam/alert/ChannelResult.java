package com.example.tam.alert;

import lombok.Value;

/**
 * 单通道发送结果：扇出时逐通道落库，失败原因可追溯。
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

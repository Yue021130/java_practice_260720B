package com.example.dqp.delay;

import lombok.Value;

/**
 * 延迟消息：订单 id + 到期时间戳（毫秒）。
 * Redis ZSET 中 member=orderId，score=cancelAt。
 */
@Value
public class DelayMessage {

    Long orderId;
    long cancelAt;
}

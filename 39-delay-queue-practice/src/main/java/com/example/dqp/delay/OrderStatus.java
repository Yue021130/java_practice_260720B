package com.example.dqp.delay;

/**
 * 订单状态机（三态）。
 *
 * <p>所有流转都用条件 UPDATE（WHERE status='PENDING_PAY'）：
 * 重复投递、多实例并发消费、支付与取消竞态，最终只有一个线程
 * 能流转成功——状态机本身就是幂等防线。</p>
 */
public final class OrderStatus {

    public static final String PENDING_PAY = "PENDING_PAY";
    public static final String PAID = "PAID";
    public static final String CANCELLED = "CANCELLED";

    private OrderStatus() {
    }
}

package com.example.jsl.logging;

import lombok.extern.slf4j.Slf4j;
import net.logstash.logback.argument.StructuredArguments;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 四类演示日志：覆盖结构化日志的全部要素。
 *
 * <p>MDC 与 StructuredArguments 的分工（八股）：MDC 放**上下文**
 * （traceId/userId——一次请求内所有日志共享，在 Filter 里 set）；
 * StructuredArguments.keyValue 放**本条日志特有的业务字段**
 * （orderId/amount）。两者在 JSON 输出里都是平级字段，但语义不同。</p>
 */
@Slf4j
@Service
public class LogDemoService {

    /** ① 普通业务日志：纯 message */
    public void plainBusiness() {
        log.info("订单创建流程开始，校验入参完成");
    }

    /** ② 带链路上下文：MDC traceId/userId（模拟请求级上下文） */
    public String withMdc() {
        String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        MDC.put("traceId", traceId);
        MDC.put("userId", "admin");
        try {
            log.info("订单支付回调处理中");
            log.info("订单支付回调处理完成");
        } finally {
            MDC.clear();
        }
        return traceId;
    }

    /** ③ 带业务字段：StructuredArguments.kv——日志变数据的关键 */
    public void withBusinessFields() {
        long orderId = (long) (Math.random() * 1_000_000);
        double amount = Math.random() * 1000;
        log.info("订单支付成功 {}",
                StructuredArguments.kv("order_id", orderId),
                StructuredArguments.kv("amount", String.format("%.2f", amount)),
                StructuredArguments.kv("pay_channel", "ALIPAY"));
    }

    /** ④ 异常栈：验证多行 stack_trace 序列化为单字段、不炸 JSON */
    public void withException() {
        try {
            throw new IllegalStateException("模拟支付网关超时");
        } catch (IllegalStateException e) {
            log.error("订单支付失败，等待重试", e);
        }
    }

    /** 同一条日志的文本形态（对照展示用，不经 logger） */
    public String textForm() {
        return "2026-10-08 14:30:00.123 INFO  [http-nio-8080-exec-1] [a1b2c3d4] c.e.j.OrderService - "
                + "订单支付成功 orderId=123456 amount=999.50 channel=ALIPAY";
    }

    /** 同一条日志的 JSON 形态（对照展示用，不经 logger） */
    public String jsonForm() {
        return "{"
                + "\"@timestamp\":\"2026-10-08T06:30:00.123+00:00\","
                + "\"level\":\"INFO\","
                + "\"logger_name\":\"c.e.j.OrderService\","
                + "\"trace_id\":\"a1b2c3d4\","
                + "\"user_id\":\"admin\","
                + "\"message\":\"订单支付成功\","
                + "\"order_id\":123456,"
                + "\"amount\":\"999.50\","
                + "\"pay_channel\":\"ALIPAY\""
                + "}";
    }
}

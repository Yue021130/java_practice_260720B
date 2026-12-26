package com.example.sal.alert;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 敏感操作注解：删除/导出/权限变更等高风险动作标注后，
 * 执行成功即实时推送告警（操作人/IP/参数摘要）——敏感操作
 * 治理从「wiki 清单」变成「机制兜底」（呼应 35 章机制兜底思想）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface SensitiveOp {

    /** 操作名，如「删除订单」「导出用户数据」 */
    String value();
}

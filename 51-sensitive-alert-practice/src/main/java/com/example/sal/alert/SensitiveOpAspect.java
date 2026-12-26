package com.example.sal.alert;

import cn.dev33.satoken.stp.StpUtil;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;

/**
 * 敏感操作 AOP：@SensitiveOp 标注的方法执行<strong>成功后</strong>
 * 推送实时告警（失败的操作可能是误触，成功的操作才是既成事实）。
 */
@Slf4j
@Aspect
@Component
public class SensitiveOpAspect {

    private final AlertService alertService;

    public SensitiveOpAspect(AlertService alertService) {
        this.alertService = alertService;
    }

    @Around("@annotation(sensitiveOp)")
    public Object around(ProceedingJoinPoint pjp, SensitiveOp sensitiveOp) throws Throwable {
        Object result = pjp.proceed();
        try {
            alertService.send(AlertMessage.sensitiveOp(
                    sensitiveOp.value(), currentOperator(), buildDetail(pjp)));
        } catch (Exception e) {
            log.error("敏感操作告警失败", e);
        }
        return result;
    }

    private String currentOperator() {
        try {
            return String.valueOf(StpUtil.getLoginId());
        } catch (Exception e) {
            return "anonymous";
        }
    }

    private String buildDetail(ProceedingJoinPoint pjp) {
        StringBuilder sb = new StringBuilder("方法: ")
                .append(((MethodSignature) pjp.getSignature()).getDeclaringType().getSimpleName())
                .append('#').append(pjp.getSignature().getName());
        Object[] args = pjp.getArgs();
        if (args != null && args.length > 0) {
            sb.append("\n参数: ");
            for (int i = 0; i < Math.min(args.length, 3); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(String.valueOf(args[i]));
            }
        }
        sb.append("\nIP: ").append(currentIp());
        return sb.toString();
    }

    private String currentIp() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) {
                return "-";
            }
            HttpServletRequest request = attrs.getRequest();
            String ip = request.getHeader("X-Forwarded-For");
            return ip == null ? request.getRemoteAddr() : ip.split(",")[0].trim();
        } catch (Exception e) {
            return "-";
        }
    }
}

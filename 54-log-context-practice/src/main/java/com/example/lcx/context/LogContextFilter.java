package com.example.lcx.context;

import cn.dev33.satoken.stp.StpUtil;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

/**
 * 日志上下文统一注入 Filter：每行日志自带身份标签。
 *
 * <p>MDC 字段字典（与 pattern 一一对应）：</p>
 * <ul>
 *   <li>traceId：链路 ID（透传或生成）</li>
 *   <li>userId：登录用户（关键坑——必须在 Sa-Token 认证 Filter 之后
 *   注册，否则 StpUtil 拿不到登录态，永远 anonymous）</li>
 *   <li>clientIp：X-Forwarded-For 优先（代理后真实 IP），否则 remoteAddr</li>
 *   <li>requestPath / method：请求路径与方法</li>
 * </ul>
 *
 * <p>finally 全清：Tomcat 线程复用，不清理下个请求串用旧身份
 * （37 章同款铁律）。</p>
 */
@Slf4j
@Component
@Order(Ordered.LOWEST_PRECEDENCE)   // 在 Sa-Token 认证 Filter 之后（userId 才能拿到）
public class LogContextFilter extends OncePerRequestFilter {

    public static final String HEADER_TRACE_ID = "X-Trace-Id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        // traceId：上游传则沿用，否则生成
        String traceId = request.getHeader(HEADER_TRACE_ID);
        if (traceId == null || traceId.trim().isEmpty()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        MDC.put("traceId", traceId);
        MDC.put("userId", currentUserId());
        MDC.put("clientIp", clientIp(request));
        MDC.put("requestPath", request.getRequestURI());
        MDC.put("method", request.getMethod());
        response.setHeader(HEADER_TRACE_ID, traceId);
        try {
            chain.doFilter(request, response);
        } finally {
            // 全部清理：线程复用污染防不住就永远 anonymous 串号
            MDC.clear();
        }
    }

    /** 已登录取用户名；未登录 anonymous（不是 null，pattern 输出对齐） */
    private String currentUserId() {
        try {
            Object loginId = StpUtil.getLoginIdDefaultNull();
            return loginId == null ? "anonymous" : String.valueOf(loginId);
        } catch (Exception e) {
            return "anonymous";
        }
    }

    /** X-Forwarded-For 优先：取第一个（最外层代理）；无则 remoteAddr */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isEmpty()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}

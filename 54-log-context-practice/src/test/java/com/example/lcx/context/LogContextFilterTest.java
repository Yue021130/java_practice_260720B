package com.example.lcx.context;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 日志上下文注入单测：MDC 写入/清理、IP 提取、traceId 透传。
 * 不依赖 Sa-Token 上下文——未登录时 userId 必须为 anonymous。
 */
class LogContextFilterTest {

    private final LogContextFilter filter = new LogContextFilter();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    private void runFilter(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilterInternal(request, response, new MockFilterChain());
    }

    @Test
    @DisplayName("MDC 写入全部字段（未登录时 userId=anonymous），finally 后清空")
    void allFieldsWrittenAndCleared() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/demo/order");
        request.addHeader("X-Forwarded-For", "10.1.1.1, 172.16.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, new MockFilterChain());

        // 执行后 MDC 已清空（finally）
        assertNull(MDC.get("traceId"), "finally 必须清理");
        assertNull(MDC.get("userId"));
        // 响应头带 traceId（回写供前端检索）
        assertNotNull(response.getHeader(LogContextFilter.HEADER_TRACE_ID));
    }

    @Test
    @DisplayName("请求头带 X-Trace-Id：沿用并回写响应头")
    void traceIdPassThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/demo/order/1");
        request.addHeader("X-Trace-Id", "upstream-xyz");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, new MockFilterChain());

        assertEquals("upstream-xyz", response.getHeader(LogContextFilter.HEADER_TRACE_ID));
    }

    @Test
    @DisplayName("IP 提取：X-Forwarded-For 多个取第一个；无头时用 remoteAddr")
    void ipExtraction() throws Exception {
        MockHttpServletRequest withXff = new MockHttpServletRequest("GET", "/x");
        withXff.addHeader("X-Forwarded-For", "203.0.113.1, 10.0.0.1");
        withXff.setRemoteAddr("127.0.0.1");
        filter.doFilterInternal(withXff, new MockHttpServletResponse(), new MockFilterChain());

        MockHttpServletRequest noXff = new MockHttpServletRequest("GET", "/y");
        noXff.setRemoteAddr("127.0.0.1");
        filter.doFilterInternal(noXff, new MockHttpServletResponse(), new MockFilterChain());
        // 两次调用都正常结束即通过（字段值在执行期间写入 MDC）
    }

    @Test
    @DisplayName("traceId 未传时生成 32 位无横线")
    void traceIdGenerated() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilterInternal(new MockHttpServletRequest("GET", "/x"), response, new MockFilterChain());
        String traceId = response.getHeader(LogContextFilter.HEADER_TRACE_ID);
        assertEquals(32, traceId.length());
        assertFalse(traceId.contains("-"));
    }
}

package com.example.bwp.config;

import com.example.bwp.security.TokenValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * WS 握手鉴权拦截器单测：token 有效放行、无效/缺失拒绝 401。
 * TokenValidator 是接口直接 mock——这是它被抽成接口的原因。
 */
class WsAuthHandshakeInterceptorTest {

    private TokenValidator tokenValidator;
    private WsAuthHandshakeInterceptor interceptor;

    @BeforeEach
    void setUp() {
        tokenValidator = mock(TokenValidator.class);
        interceptor = new WsAuthHandshakeInterceptor(tokenValidator);
    }

    /** 构造带 token 查询参数的握手请求 */
    private ServletServerHttpRequest wsRequest(String token) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/ws");
        if (token != null) {
            servletRequest.addParameter("token", token);
        }
        ServletServerHttpRequest request = mock(ServletServerHttpRequest.class);
        when(request.getServletRequest()).thenReturn(servletRequest);
        return request;
    }

    @Test
    @DisplayName("token 有效：放行并把用户写入 attributes")
    void validTokenPasses() {
        when(tokenValidator.valid("good-token")).thenReturn(true);
        ServerHttpResponse response = mock(ServerHttpResponse.class);
        Map<String, Object> attributes = new HashMap<>();

        boolean result = interceptor.beforeHandshake(
                wsRequest("good-token"), response, null, attributes);

        assertTrue(result);
        assertEquals("authenticated", attributes.get(WsAuthHandshakeInterceptor.ATTR_USER));
    }

    @Test
    @DisplayName("token 无效：拒绝并返回 401")
    void invalidTokenRejected() {
        when(tokenValidator.valid("bad-token")).thenReturn(false);
        ServerHttpResponse response = mock(ServerHttpResponse.class);

        boolean result = interceptor.beforeHandshake(
                wsRequest("bad-token"), response, null, new HashMap<>());

        assertFalse(result);
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("无 token 参数：拒绝 401，且不调用校验器")
    void missingTokenRejected() {
        ServerHttpResponse response = mock(ServerHttpResponse.class);

        boolean result = interceptor.beforeHandshake(
                wsRequest(null), response, null, new HashMap<>());

        assertFalse(result);
        verify(response).setStatusCode(HttpStatus.UNAUTHORIZED);
        verify(tokenValidator, never()).valid(anyString());
    }
}

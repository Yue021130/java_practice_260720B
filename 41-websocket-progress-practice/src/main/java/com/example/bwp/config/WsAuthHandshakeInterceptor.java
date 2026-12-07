package com.example.bwp.config;

import com.example.bwp.security.TokenValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * WebSocket 握手鉴权拦截器——**WS 唯一的鉴权时机**。
 *
 * <p>为什么不能在消息层鉴权：STOMP 消息进来时已经占用连接资源，
 * 且握手后服务端主动向客户端发消息（推送），无请求-响应上下文可挂
 * 拦截器。所以必须在 HTTP 握手阶段（本类）把住：token 非法直接
 * 返回 401 拒绝升级连接。</p>
 *
 * <p>token 携带方式：浏览器 WebSocket API 不能自定义请求头，
 * 走查询参数 /ws?token=xxx（生产应配合 wss + 短时效 token 降低
 * 泄露风险）。校验通过的用户名放 attributes，业务消息处理时可取。</p>
 */
@Slf4j
@Component
public class WsAuthHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_USER = "ws.user";

    private final TokenValidator tokenValidator;

    public WsAuthHandshakeInterceptor(TokenValidator tokenValidator) {
        this.tokenValidator = tokenValidator;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String token = null;
        if (request instanceof ServletServerHttpRequest) {
            token = ((ServletServerHttpRequest) request).getServletRequest().getParameter("token");
        }
        if (token == null || !tokenValidator.valid(token)) {
            log.warn("WS 握手鉴权失败：token 缺失或无效");
            response.setStatusCode(org.springframework.http.HttpStatus.UNAUTHORIZED);
            return false; // 拒绝升级连接
        }
        attributes.put(ATTR_USER, "authenticated");
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // 无需处理
    }
}

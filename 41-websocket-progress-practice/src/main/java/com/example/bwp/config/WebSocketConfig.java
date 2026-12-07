package com.example.bwp.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket/STOMP 配置。
 *
 * <p>端点 /ws 开 SockJS 回退（老浏览器/ restrictive 代理降级为
 * 轮询长轮询）；消息代理只开 /topic 广播前缀——本章是服务端推送
 * 场景，不需要 /queue 点对点与应用目的地 /app。</p>
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WsAuthHandshakeInterceptor authInterceptor;

    public WebSocketConfig(WsAuthHandshakeInterceptor authInterceptor) {
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .addInterceptors(authInterceptor)
                .setAllowedOriginPatterns("*")   // 与 CORS 同源策略对齐；生产收紧为具体域名
                .withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // 服务端推送前缀：客户端 SUBSCRIBE /topic/progress/{batchId}
        registry.enableSimpleBroker("/topic");
        // 预留：客户端 SEND 前缀（本章不用）
        registry.setApplicationDestinationPrefixes("/app");
    }
}

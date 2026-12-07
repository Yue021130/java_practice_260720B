package com.example.bwp.security;

/**
 * 令牌校验接口：抽出接口是为了让 WebSocket 握手拦截器可单测
 * （Sa-Token 的 StpUtil 是静态门面，无法 mock）。
 */
public interface TokenValidator {

    /**
     * 校验令牌是否有效。
     *
     * @param token 原始 token 值（WS 握手从查询参数获取）
     * @return true=有效；任何异常都返回 false
     */
    boolean valid(String token);
}

package com.example.bwp.security;

import cn.dev33.satoken.stp.StpUtil;
import org.springframework.stereotype.Component;

/**
 * Sa-Token 版令牌校验实现。
 */
@Component
public class SaTokenTokenValidator implements TokenValidator {

    @Override
    public boolean valid(String token) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        try {
            // getLoginIdByToken 能解析即视为有效；异常（过期/伪造）一律拒绝
            return StpUtil.getLoginIdByToken(token) != null;
        } catch (Exception e) {
            return false;
        }
    }
}

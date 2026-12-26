package com.example.sal.alert;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 钉钉通道单测：payload 结构（markdown/at）、未配置 disabled。
 */
class DingTalkAlertChannelTest {

    @Test
    @DisplayName("payload：msgtype=markdown，at.atMobiles 含配置手机号")
    void payloadStructure() {
        DingTalkAlertChannel channel = new DingTalkAlertChannel("https://oapi.dingtalk.com/robot/send?access_token=x", "13800000000");
        RestTemplate mockRest = mock(RestTemplate.class);
        when(mockRest.postForObject(anyString(), any(), any(Class.class)))
                .thenAnswer(inv -> {
                    Map<String, Object> body = inv.getArgument(1);
                    assertEquals("markdown", body.get("msgtype"));
                    @SuppressWarnings("unchecked")
                    Map<String, Object> at = (Map<String, Object>) body.get("at");
                    assertTrue(((java.util.List<String>) at.get("atMobiles")).contains("13800000000"));
                    @SuppressWarnings("unchecked")
                    Map<String, Object> markdown = (Map<String, Object>) body.get("markdown");
                    String text = String.valueOf(markdown.get("text"));
                    assertTrue(text.contains("【敏感操作】删除订单"));
                    return java.util.Collections.singletonMap("errcode", 0);
                });
        inject(channel, mockRest);

        ChannelResult result = channel.send(AlertMessage.sensitiveOp("删除订单", "admin", "参数: 1"));

        assertTrue(result.isSuccess());
        assertTrue(channel.isEnabled());
    }

    @Test
    @DisplayName("未配置 webhook：disabled 且发送返回失败原因")
    void disabledWithoutWebhook() {
        DingTalkAlertChannel channel = new DingTalkAlertChannel("", "");
        assertFalse(channel.isEnabled());
        ChannelResult result = channel.send(AlertMessage.sensitiveOp("x", "admin", "d"));
        assertFalse(result.isSuccess());
        assertTrue(result.getError().contains("webhook"));
    }

    private void inject(DingTalkAlertChannel channel, RestTemplate mockRest) {
        try {
            java.lang.reflect.Field f = DingTalkAlertChannel.class.getDeclaredField("restTemplate");
            f.setAccessible(true);
            f.set(channel, mockRest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

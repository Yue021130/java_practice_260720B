package com.example.tam.alert;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 企微通道单测：payload 结构、未配置禁用、HTTP 失败兜底。
 */
class WeComAlertChannelTest {

    @Test
    @DisplayName("发送成功：errcode=0 返回 success")
    void sendOk() {
        WeComAlertChannel channel = new WeComAlertChannel("https://qyapi.weixin.qq.com/fake");
        // 用反射替换内部 RestTemplate 为 mock（通道内部 new 了 RestTemplate）
        RestTemplate mockRest = mock(RestTemplate.class);
        when(mockRest.postForObject(anyString(), any(), any(Class.class)))
                .thenReturn(mapOf("errcode", 0));
        inject(channel, mockRest);

        ChannelResult result = channel.send(
                AlertMessage.of("jobA", "标题", "内容", "ERROR"));

        assertTrue(result.isSuccess());
        assertEquals("wecom", result.getChannel());
        assertTrue(channel.isEnabled());
    }

    @Test
    @DisplayName("markdown payload 结构：msgtype + content 含级别与任务名")
    void payloadStructure() {
        WeComAlertChannel channel = new WeComAlertChannel("https://fake");
        RestTemplate mockRest = mock(RestTemplate.class);
        when(mockRest.postForObject(anyString(), any(), any(Class.class)))
                .thenAnswer(inv -> {
                    Map<String, Object> body = inv.getArgument(1);
                    assertEquals("markdown", body.get("msgtype"));
                    @SuppressWarnings("unchecked")
                    Map<String, Object> markdown = (Map<String, Object>) body.get("markdown");
                    String content = String.valueOf(markdown.get("content"));
                    assertTrue(content.contains("[ERROR]"));
                    assertTrue(content.contains("jobA"));
                    assertTrue(content.contains("内容"));
                    return mapOf("errcode", 0);
                });
        inject(channel, mockRest);

        channel.send(AlertMessage.of("jobA", "标题", "内容", "ERROR"));
    }

    @Test
    @DisplayName("未配置 webhook：disabled 且发送返回失败原因")
    void disabledWhenNoWebhook() {
        WeComAlertChannel channel = new WeComAlertChannel("");
        assertFalse(channel.isEnabled());
        ChannelResult result = channel.send(
                AlertMessage.of("jobA", "标题", "内容", "INFO"));
        assertFalse(result.isSuccess());
        assertTrue(result.getError().contains("webhook"));
    }

    @Test
    @DisplayName("HTTP 异常兜底为失败结果，不向外抛")
    void httpExceptionHandled() {
        WeComAlertChannel channel = new WeComAlertChannel("https://fake");
        RestTemplate mockRest = mock(RestTemplate.class);
        when(mockRest.postForObject(anyString(), any(), any(Class.class)))
                .thenThrow(new RuntimeException("连接超时"));
        inject(channel, mockRest);

        ChannelResult result = channel.send(
                AlertMessage.of("jobA", "标题", "内容", "WARN"));
        assertFalse(result.isSuccess());
        assertEquals("连接超时", result.getError());
    }

    /** 反射注入 RestTemplate（通道内部直接 new，测试用） */
    private void inject(WeComAlertChannel channel, RestTemplate mockRest) {
        try {
            java.lang.reflect.Field f = WeComAlertChannel.class.getDeclaredField("restTemplate");
            f.setAccessible(true);
            f.set(channel, mockRest);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Java 8 没有 Map.of，测试里用这个小工具 */
    private static Map<String, Object> mapOf(String key, Object value) {
        Map<String, Object> map = new java.util.HashMap<>();
        map.put(key, value);
        return map;
    }
}

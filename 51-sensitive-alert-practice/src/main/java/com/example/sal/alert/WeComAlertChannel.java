package com.example.sal.alert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 企业微信群机器人告警通道（复用 40 章 markdown 协议）。
 */
@Slf4j
@Component
public class WeComAlertChannel implements AlertChannel {

    private final String webhook;
    private final RestTemplate restTemplate = new RestTemplate();

    public WeComAlertChannel(@Value("${alert.wecom.webhook:}") String webhook) {
        this.webhook = webhook;
    }

    @Override
    public String channelName() {
        return "wecom";
    }

    @Override
    public boolean isEnabled() {
        return webhook != null && !webhook.isEmpty();
    }

    @Override
    public ChannelResult send(AlertMessage message) {
        if (!isEnabled()) {
            return ChannelResult.fail(channelName(), "未配置 alert.wecom.webhook");
        }
        try {
            Map<String, Object> markdown = new HashMap<>();
            markdown.put("content", "### " + message.getTitle() + "\n> " + message.getContent());
            Map<String, Object> body = new HashMap<>();
            body.put("msgtype", "markdown");
            body.put("markdown", markdown);
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restTemplate.postForObject(webhook, body, Map.class);
            if (resp != null && ((Number) resp.getOrDefault("errcode", -1)).intValue() == 0) {
                return ChannelResult.ok(channelName());
            }
            return ChannelResult.fail(channelName(), String.valueOf(resp));
        } catch (Exception e) {
            return ChannelResult.fail(channelName(), e.getMessage());
        }
    }
}

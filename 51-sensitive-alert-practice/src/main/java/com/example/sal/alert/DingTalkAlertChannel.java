package com.example.sal.alert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * 钉钉群机器人告警通道（40 章没有，本章补齐文档点名的双通道）。
 *
 * <p>与企微的差异：markdown 协议几乎一致，但 @人要用顶层
 * at.atMobiles 数组（企微是写在文本里的 @手机号）；频率限制同为
 * 20 条/分钟级，冷却逻辑两通道共用。</p>
 */
@Slf4j
@Component
public class DingTalkAlertChannel implements AlertChannel {

    private final String webhook;
    private final String atMobiles;
    private final RestTemplate restTemplate = new RestTemplate();

    public DingTalkAlertChannel(@Value("${alert.dingtalk.webhook:}") String webhook,
                                @Value("${alert.dingtalk.at-mobiles:}") String atMobiles) {
        this.webhook = webhook;
        this.atMobiles = atMobiles;
    }

    @Override
    public String channelName() {
        return "dingtalk";
    }

    @Override
    public boolean isEnabled() {
        return webhook != null && !webhook.isEmpty();
    }

    @Override
    public ChannelResult send(AlertMessage message) {
        if (!isEnabled()) {
            return ChannelResult.fail(channelName(), "未配置 alert.dingtalk.webhook");
        }
        try {
            Map<String, Object> markdown = new HashMap<>();
            markdown.put("title", message.getTitle());
            markdown.put("text", "### " + message.getTitle() + "\n\n" + message.getContent());
            Map<String, Object> body = new HashMap<>();
            body.put("msgtype", "markdown");
            body.put("markdown", markdown);
            if (atMobiles != null && !atMobiles.isEmpty()) {
                Map<String, Object> at = new HashMap<>();
                at.put("atMobiles", Arrays.asList(atMobiles.split(",")));
                at.put("isAtAll", false);
                body.put("at", at);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restTemplate.postForObject(webhook, body, Map.class);
            // 钉钉成功响应 errcode=0
            if (resp != null && ((Number) resp.getOrDefault("errcode", -1)).intValue() == 0) {
                return ChannelResult.ok(channelName());
            }
            return ChannelResult.fail(channelName(), String.valueOf(resp));
        } catch (Exception e) {
            return ChannelResult.fail(channelName(), e.getMessage());
        }
    }
}

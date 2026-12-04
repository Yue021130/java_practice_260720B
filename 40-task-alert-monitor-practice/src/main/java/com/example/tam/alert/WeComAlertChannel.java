package com.example.tam.alert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 企业微信告警通道：群机器人 webhook。
 *
 * <p>接入方式：企微群 → 设置 → 群机器人 → 添加 → 复制 webhook 地址，
 * 配置到 alert.wecom.webhook（环境变量 WECOM_WEBHOOK）。</p>
 *
 * <p>机器人消息为 markdown 格式；频率限制约 20 条/分钟，
 * 与 AlertService 的冷却窗口配合不会触限。</p>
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
            // 企微机器人 markdown 消息体
            Map<String, Object> markdown = new HashMap<>();
            markdown.put("content", buildMarkdown(message));
            Map<String, Object> body = new HashMap<>();
            body.put("msgtype", "markdown");
            body.put("markdown", markdown);

            @SuppressWarnings("unchecked")
            Map<String, Object> response = restTemplate.postForObject(webhook, body, Map.class);
            // 企微返回 errcode=0 表示发送成功
            if (response != null && ((Number) response.getOrDefault("errcode", -1)).intValue() == 0) {
                return ChannelResult.ok(channelName());
            }
            return ChannelResult.fail(channelName(), String.valueOf(response));
        } catch (Exception e) {
            log.error("企微告警发送失败", e);
            return ChannelResult.fail(channelName(), e.getMessage());
        }
    }

    /** 渲染 markdown：标题按级别着色（企微支持 font color） */
    private String buildMarkdown(AlertMessage message) {
        String color = "ERROR".equals(message.getLevel()) ? "warning" : "info";
        return "### <font color=\"" + color + "\">[" + message.getLevel() + "] "
                + message.getTitle() + "</font>\n"
                + "> 任务：" + message.getTaskName() + "\n"
                + "> 时间：" + message.getTimestamp() + "\n\n"
                + message.getContent();
    }
}

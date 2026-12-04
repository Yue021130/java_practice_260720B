package com.example.tam.alert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * 邮件告警通道。
 *
 * <p>isEnabled 的判定依赖两个条件：Spring 已装配 JavaMailSender
 * （spring.mail.host 有值才会自动配置，否则容器里没有这个 Bean，
 * 用 ObjectProvider 懒获取兜底）且配置了收件人 alert.email.to。
 * 未配置时通道自动 disabled，不阻塞应用启动。</p>
 */
@Slf4j
@Component
public class EmailAlertChannel implements AlertChannel {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String to;
    private final String from;

    public EmailAlertChannel(ObjectProvider<JavaMailSender> mailSenderProvider,
                             @Value("${alert.email.to:}") String to,
                             @Value("${alert.email.from:}") String from) {
        this.mailSenderProvider = mailSenderProvider;
        this.to = to;
        this.from = from;
    }

    @Override
    public String channelName() {
        return "email";
    }

    @Override
    public boolean isEnabled() {
        return mailSenderProvider.getIfAvailable() != null
                && to != null && !to.isEmpty();
    }

    @Override
    public ChannelResult send(AlertMessage message) {
        if (!isEnabled()) {
            return ChannelResult.fail(channelName(),
                    "未配置 SMTP（spring.mail.*）或收件人（alert.email.to）");
        }
        try {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(from);
            mail.setTo(to.split(","));
            mail.setSubject("[" + message.getLevel() + "] " + message.getTitle());
            mail.setText("任务：" + message.getTaskName()
                    + "\n时间：" + message.getTimestamp()
                    + "\n\n" + message.getContent());
            sender.send(mail);
            return ChannelResult.ok(channelName());
        } catch (Exception e) {
            log.error("邮件告警发送失败", e);
            return ChannelResult.fail(channelName(), e.getMessage());
        }
    }
}

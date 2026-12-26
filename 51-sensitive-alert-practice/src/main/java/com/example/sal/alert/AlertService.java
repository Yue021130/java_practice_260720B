package com.example.sal.alert;

import com.example.sal.entity.AlertRecord;
import com.example.sal.mapper.AlertRecordMapper;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 告警服务：扇出 + 冷却去重 + 落库 + 时效统计。
 *
 * <p>冷却窗口：同一「告警源 + 标题指纹」1 分钟内只推一次——异常
 * 刷屏时群消息从 100 条/分钟压到 1 条/分钟，第一条即达（时效不受
 * 影响，丢的是重复信息）。</p>
 */
@Slf4j
@Service
public class AlertService {

    /** 冷却窗口：毫秒 */
    private static final long COOLDOWN_MS = 60_000;

    private final List<AlertChannel> channels;
    private final AlertRecordMapper alertRecordMapper;
    /** 冷却记录：source+title 指纹 → 上次推送时间 */
    private final Map<String, Long> lastSentAt = new ConcurrentHashMap<>();
    /** 时效统计：最近一条「产生→推送完成」耗时 */
    private volatile Latency lastLatency;

    public AlertService(List<AlertChannel> channels, AlertRecordMapper alertRecordMapper) {
        this.channels = channels;
        this.alertRecordMapper = alertRecordMapper;
    }

    /**
     * 发送告警（日志 Appender / 敏感操作 AOP 共用入口）。
     * producedAt 传日志事件时间戳，用于实测「发现时效」。
     */
    public List<ChannelResult> send(AlertMessage message, long producedAtNanos) {
        if (inCooldown(message)) {
            return new ArrayList<>();
        }
        markSent(message);
        List<ChannelResult> results = new ArrayList<>();
        for (AlertChannel channel : channels) {
            ChannelResult result = channel.isEnabled()
                    ? safeSend(channel, message)
                    : ChannelResult.fail(channel.channelName(), "通道未配置");
            results.add(result);
            saveRecord(message, result);
        }
        lastLatency = new Latency(System.nanoTime() - producedAtNanos,
                System.currentTimeMillis(), results.stream().anyMatch(ChannelResult::isSuccess));
        return results;
    }

    /** 便捷入口：立即产生的事件 */
    public List<ChannelResult> send(AlertMessage message) {
        return send(message, System.nanoTime());
    }

    private ChannelResult safeSend(AlertChannel channel, AlertMessage message) {
        try {
            return channel.send(message);
        } catch (Exception e) {
            log.error("通道 [{}] 发送异常", channel.channelName(), e);
            return ChannelResult.fail(channel.channelName(), e.getMessage());
        }
    }

    private void saveRecord(AlertMessage message, ChannelResult result) {
        try {
            AlertRecord record = new AlertRecord();
            record.setSource(message.getSource());
            record.setChannel(result.getChannel());
            record.setTitle(message.getTitle());
            record.setContent(message.getContent());
            record.setSuccess(result.isSuccess() ? 1 : 0);
            record.setError(result.getError());
            record.setCreateTime(LocalDateTime.now());
            alertRecordMapper.insert(record);
        } catch (Exception e) {
            log.error("告警记录落库失败", e);
        }
    }

    private boolean inCooldown(AlertMessage message) {
        Long last = lastSentAt.get(fingerprint(message));
        return last != null && System.currentTimeMillis() - last < COOLDOWN_MS;
    }

    private void markSent(AlertMessage message) {
        lastSentAt.put(fingerprint(message), System.currentTimeMillis());
    }

    private String fingerprint(AlertMessage message) {
        // 指纹：源 + 标题——同一 logger 的重复 ERROR 视为同一条
        return message.getSource() + ":" + message.getTitle();
    }

    public Latency getLastLatency() {
        return lastLatency;
    }

    @Value
    public static class Latency {
        /** 产生到推送完成的纳秒耗时 */
        long elapsedNanos;
        long measuredAtMillis;
        boolean anySuccess;
    }
}

package com.example.tam.alert;

import com.example.tam.entity.AlertRecord;
import com.example.tam.mapper.AlertRecordMapper;
import com.example.tam.monitor.TaskStats;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 告警服务：规则判定 + 冷却去重 + 通道扇出 + 落库。
 *
 * <p>三层职责拆在这里而不是塞进通道实现：</p>
 * <ol>
 *   <li>规则：连续失败 >= 3 → ERROR；执行 >= 5 次且成功率 < 50% → WARN；
 *   规则判定只依赖 TaskStats，通道不知道规则存在；</li>
 *   <li>冷却：同一「任务+级别」5 分钟内只发一次——任务持续失败时
 *   不会每分钟轰炸告警群（告警风暴治理的核心手段）；</li>
 *   <li>扇出：遍历所有 AlertChannel 实现，enabled 的逐个发送，
 *   单通道失败不影响其他通道，结果逐条落 alert_event 表。</li>
 * </ol>
 */
@Slf4j
@Service
public class AlertService {

    /** 连续失败达到该值 → ERROR 告警 */
    private static final int CONSECUTIVE_FAILURE_THRESHOLD = 3;
    /** 成功率告警的最小样本数（样本太少时成功率无统计意义） */
    private static final int MIN_SAMPLES = 5;
    /** 冷却窗口：毫秒 */
    private static final long COOLDOWN_MS = 5 * 60 * 1000L;

    private final List<AlertChannel> channels;
    private final AlertRecordMapper alertRecordMapper;
    /** 冷却记录：taskName+level → 上次发送时间 */
    private final Map<String, Long> lastSentAt = new ConcurrentHashMap<>();

    public AlertService(List<AlertChannel> channels, AlertRecordMapper alertRecordMapper) {
        this.channels = channels;
        this.alertRecordMapper = alertRecordMapper;
    }

    /**
     * 任务失败后的规则入口（由 TaskMonitor 回调）。
     * 命中规则且不在冷却期才真正发送。
     */
    public void onTaskFailed(String taskName, TaskStats stats) {
        String level = null;
        String title = null;
        if (stats.getConsecutiveFailures() >= CONSECUTIVE_FAILURE_THRESHOLD) {
            level = "ERROR";
            title = "任务连续失败 " + stats.getConsecutiveFailures() + " 次";
        } else if (stats.getExecutions() >= MIN_SAMPLES
                && stats.getSuccessRate() < 0.5) {
            level = "WARN";
            title = String.format("任务成功率跌破 50%%（%.0f%%）",
                    stats.getSuccessRate() * 100);
        }
        if (level == null || inCooldown(taskName, level)) {
            return;
        }
        AlertMessage message = AlertMessage.of(taskName, title,
                String.format("执行 %d 次，失败 %d 次，平均耗时 %dms，最近耗时 %dms",
                        stats.getExecutions(), stats.getFailures(),
                        stats.getAvgDurationMs(), stats.getLastDurationMs()),
                level);
        sendAlert(message);
    }

    /**
     * 发送告警（手动测试 / 规则触发共用入口）：
     * 扇出到全部 enabled 通道，逐通道落库。
     */
    public List<ChannelResult> sendAlert(AlertMessage message) {
        markSent(message.getTaskName(), message.getLevel());
        List<ChannelResult> results = new ArrayList<>();
        for (AlertChannel channel : channels) {
            ChannelResult result;
            if (!channel.isEnabled()) {
                result = ChannelResult.fail(channel.channelName(), "通道未配置");
            } else {
                result = safeSend(channel, message);
            }
            results.add(result);
            saveRecord(message, result);
        }
        return results;
    }

    /** 通道发送的异常兜底：任何通道抛异常都不影响扇出继续 */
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
            record.setTaskName(message.getTaskName());
            record.setChannel(result.getChannel());
            record.setTitle(message.getTitle());
            record.setContent(message.getContent());
            record.setLevel(message.getLevel());
            record.setSuccess(result.isSuccess() ? 1 : 0);
            record.setError(result.getError());
            record.setCreateTime(LocalDateTime.now());
            alertRecordMapper.insert(record);
        } catch (Exception e) {
            // 落库失败不阻断告警链路（告警优先于审计）
            log.error("告警记录落库失败", e);
        }
    }

    private boolean inCooldown(String taskName, String level) {
        Long last = lastSentAt.get(taskName + ":" + level);
        return last != null && System.currentTimeMillis() - last < COOLDOWN_MS;
    }

    private void markSent(String taskName, String level) {
        lastSentAt.put(taskName + ":" + level, System.currentTimeMillis());
    }
}

package com.example.tam.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.tam.alert.AlertChannel;
import com.example.tam.alert.AlertMessage;
import com.example.tam.alert.AlertService;
import com.example.tam.alert.ChannelResult;
import com.example.tam.common.Result;
import com.example.tam.dto.AlertTestDTO;
import com.example.tam.dto.ChannelVO;
import com.example.tam.entity.AlertRecord;
import com.example.tam.mapper.AlertRecordMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 告警接口：手动触发测试告警、分页查询告警发送记录、查看各通道配置状态。
 */
@Tag(name = "告警管理", description = "手动测试告警、告警记录分页、告警通道状态")
@RestController
@RequestMapping("/api/alert")
public class AlertController {

    private final AlertService alertService;
    private final AlertRecordMapper alertRecordMapper;
    private final List<AlertChannel> alertChannels;

    public AlertController(AlertService alertService,
                           AlertRecordMapper alertRecordMapper,
                           List<AlertChannel> alertChannels) {
        this.alertService = alertService;
        this.alertRecordMapper = alertRecordMapper;
        this.alertChannels = alertChannels;
    }

    @Operation(summary = "手动触发测试告警", description = "构造 AlertMessage 扇出到所有已启用的告警通道，返回各通道发送结果")
    @PostMapping("/test")
    public Result<List<ChannelResult>> test(@Validated @RequestBody AlertTestDTO dto) {
        AlertMessage msg = AlertMessage.of(dto.getTaskName(),
                "【手动测试】任务告警：" + dto.getTaskName(),
                dto.getContent() == null ? "这是一条手动触发的告警测试消息" : dto.getContent(),
                dto.getLevel());
        return Result.ok(alertService.sendAlert(msg));
    }

    @Operation(summary = "告警记录分页", description = "alert_event 按 id 倒序分页查询")
    @GetMapping("/records/page")
    public Result<Page<AlertRecord>> recordsPage(@RequestParam(defaultValue = "1") long current,
                                                 @RequestParam(defaultValue = "10") long size) {
        Page<AlertRecord> page = new Page<>(current, size);
        alertRecordMapper.selectPage(page, new QueryWrapper<AlertRecord>().orderByDesc("id"));
        return Result.ok(page);
    }

    @Operation(summary = "告警通道状态", description = "返回所有 AlertChannel Bean 的名称与配置状态")
    @GetMapping("/channels")
    public Result<List<ChannelVO>> channels() {
        List<ChannelVO> list = alertChannels.stream()
                .map(channel -> channel.isEnabled()
                        ? new ChannelVO(channel.channelName(), "已配置")
                        : new ChannelVO(channel.channelName(), "未配置，检查 application.yml 的 alert.* 配置"))
                .collect(Collectors.toList());
        return Result.ok(list);
    }
}

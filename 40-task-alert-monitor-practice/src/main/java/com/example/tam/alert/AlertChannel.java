package com.example.tam.alert;

/**
 * 告警通道接口——本章核心抽象。
 *
 * <p>新增通道三步：①实现本接口 ②加配置 ③@Component 注册。
 * AlertService 的 List<AlertChannel> 注入会自动收集全部实现，
 * 扇出逻辑零改动（开闭原则）。原文档的钉钉实现如需保留，
 * 照 WeComAlertChannel 抄一个即可。</p>
 */
public interface AlertChannel {

    /** 通道标识（落库与展示用，如 wecom / email） */
    String channelName();

    /** 是否已配置可用；false 时扇出直接跳过（未配置 webhook/SMTP 不阻塞启动） */
    boolean isEnabled();

    /**
     * 发送告警。实现内部要 catch 全部异常转 ChannelResult.fail——
     * 单个通道失败不能影响其他通道，也不能反噬调用方。
     */
    ChannelResult send(AlertMessage message);
}

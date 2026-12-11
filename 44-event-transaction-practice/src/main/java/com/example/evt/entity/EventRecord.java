package com.example.evt.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 事件消费记录：监听器落库的结果凭证。
 *
 * <p>教学点：TX_SYNC_THROW / BEFORE_COMMIT_THROW 模式下，
 * 监听器插入的这条记录与订单在同一个事务里——监听器抛异常
 * 导致回滚时，**这条记录也会被一起回滚**，查不到记录本身就是
 * 「坑发生了」的证据。</p>
 */
@Data
@TableName("event_record")
public class EventRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 矩阵模式（MatrixModes 常量） */
    private String mode;

    private String listenerName;

    /** 关联订单号：结果判定按 orderNo 查消费记录 */
    private String orderNo;

    private String message;

    private LocalDateTime createTime;
}

package com.example.ldp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 账号（错误设计，反面教材）：唯一索引只有 username，deleted 存 0/1。
 *
 * <p>两个坑都会发生：① 删除后重建同名 → 唯一索引冲突插不进去；
 * ② 同一名字删两次 → 0/1 两个 deleted 值被占完，第三次永远插不进。
 * 保留本表用于演示「坑的现场」，生产应使用 {@link AccountGood} 的设计。</p>
 */
@Data
@TableName("account_bad")
public class AccountBad {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String nickname;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createTime;
}

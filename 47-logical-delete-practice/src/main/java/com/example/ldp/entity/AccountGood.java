package com.example.ldp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 账号（正确设计）：唯一索引带 deleted——uk(username, deleted)。
 *
 * <p>关键设计（八股）：deleted 不单存 0/1，删除时写入**当前毫秒
 * 时间戳**——同一用户名删 10 次，10 个 deleted 值各不相同，唯一
 * 索引永不冲突；未删除行 deleted=0，uk(username, deleted) 保证
 * 「活数据中用户名唯一」。若 deleted 存 0/1：删两次同名账号第二次
 * 就插不进去（0/1 两值被占完），这是最常见的坑。</p>
 */
@Data
@TableName("account_good")
public class AccountGood {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String nickname;

    /**
     * 逻辑删除标记：0=未删除；删除时=毫秒时间戳（保证唯一索引不冲突）。
     *
     * <p>@TableLogic 的 delval 直接写 SQL 表达式——removeById 时 MP
     * 生成 SET deleted = UNIX_TIMESTAMP()*1000，时间戳删除法零样板。
     * MP 方法链的查询自动追加 deleted=0 过滤（坑②的自动过滤现场）。</p>
     */
    @TableLogic(value = "0", delval = "UNIX_TIMESTAMP() * 1000")
    private Long deleted;

    private LocalDateTime createTime;
}

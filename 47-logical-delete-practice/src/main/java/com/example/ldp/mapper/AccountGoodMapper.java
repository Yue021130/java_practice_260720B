package com.example.ldp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.ldp.entity.AccountGood;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 正确设计账号的 Mapper。
 *
 * <p>恢复数据坑的载体：@TableLogic 表上 MP 会**自动过滤** deleted≠0
 * 的记录，想操作已删数据必须走手写 SQL（自动过滤不生效于 @Select/
 * @Update 注解 SQL）——这本身就是第二个坑的演示现场。</p>
 */
public interface AccountGoodMapper extends BaseMapper<AccountGood> {

    /** 手写 SQL 不自动加 deleted 条件——查出的可能包含已删数据（坑②演示/恢复用） */
    @Select("SELECT id, username, nickname, deleted, create_time FROM account_good WHERE username = #{username}")
    List<AccountGood> selectAllByUsernameManual(@Param("username") String username);

    /** 恢复：把 deleted 从时间戳改回 0（MP 方法链做不到，因为自动过滤挡着已删数据） */
    @Update("UPDATE account_good SET deleted = 0 WHERE id = #{id} AND deleted != 0")
    int restoreById(@Param("id") Long id);

    /** 已删列表（回收站）：@TableLogic 自动过滤会让 MP 方法链查不到它们 */
    @Select("SELECT id, username, nickname, deleted, create_time FROM account_good WHERE deleted != 0 ORDER BY deleted DESC")
    List<AccountGood> selectDeleted();
}

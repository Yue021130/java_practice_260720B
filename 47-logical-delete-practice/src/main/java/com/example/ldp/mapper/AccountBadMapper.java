package com.example.ldp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.ldp.entity.AccountBad;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 错误设计账号的 Mapper（坑①演示载体）。
 */
public interface AccountBadMapper extends BaseMapper<AccountBad> {

    /** 坑①现场：唯一索引只有 username——查出全部（含已删）用于演示冲突 */
    @Select("SELECT id, username, nickname, deleted, create_time FROM account_bad WHERE username = #{username}")
    List<AccountBad> selectAllByUsernameManual(@Param("username") String username);
}

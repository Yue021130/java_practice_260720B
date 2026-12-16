package com.example.bps.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bps.entity.PushUser;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface PushUserMapper extends BaseMapper<PushUser> {

    /** 范围分片查询：按主键区间取一片用户（内存友好的关键） */
    List<PushUser> selectShard(@Param("fromId") long fromId, @Param("toId") long toId);

    int insertBatch(@Param("list") List<PushUser> list);

    Long minId();

    Long maxId();
}

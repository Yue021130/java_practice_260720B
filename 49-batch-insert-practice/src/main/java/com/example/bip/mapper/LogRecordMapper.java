package com.example.bip.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bip.entity.LogRecord;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface LogRecordMapper extends BaseMapper<LogRecord> {

    /** FOREACH 多值 INSERT：每段一条 SQL */
    int insertBatch(@Param("list") List<LogRecord> list);

    /** 清空表（每次实测前对齐环境） */
    @org.apache.ibatis.annotations.Delete("TRUNCATE TABLE log_record")
    void truncate();
}

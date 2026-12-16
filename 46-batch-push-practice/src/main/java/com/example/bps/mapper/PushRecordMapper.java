package com.example.bps.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bps.entity.PushRecord;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface PushRecordMapper extends BaseMapper<PushRecord> {

    int insertBatch(@Param("list") List<PushRecord> list);
}

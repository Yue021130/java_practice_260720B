package com.example.bwp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bwp.entity.BatchTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * 批量任务 Mapper：继承 BaseMapper 自带单表 CRUD，无需编写 XML。
 */
@Mapper
public interface BatchTaskMapper extends BaseMapper<BatchTask> {
}

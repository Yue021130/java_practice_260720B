package com.example.dqp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.dqp.entity.Order;

/**
 * 订单 Mapper：BaseMapper 自带 CRUD，条件更新（pay / cancelIfPending）由 Service 层用
 * LambdaUpdateWrapper 组装，SQL 由 MyBatis-Plus 生成。
 */
public interface OrderMapper extends BaseMapper<Order> {
}

package com.example.exp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.exp.entity.Order;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.ResultType;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.cursor.Cursor;
import org.apache.ibatis.mapping.ResultSetType;

import java.util.List;

/**
 * 订单 Mapper：重点在游标查询方法。
 */
public interface OrderMapper extends BaseMapper<Order> {

    /**
     * 游标流式查询：返回 Cursor，遍历时逐行从数据库拉取。
     *
     * <p>三要素（缺一不可，八股）：</p>
     * <ul>
     *   <li>fetchSize = Integer.MIN_VALUE：MySQL 驱动的整数流式协议
     *   （逐行/小批拉取，默认 Integer.MIN_VALUE 表示逐行流式）；</li>
     *   <li>resultSetType = FORWARD_ONLY：只进游标，驱动才可流式；</li>
     *   <li>调用方全程持有事务：Cursor 依赖连接存活，事务结束连接归还，
     *   游标即失效——这是流式导出的隐性成本（长事务/连接占用）。</li>
     * </ul>
     *
     * <p>备选方案：JDBC URL 加 useCursorFetch=true（MySQL 5.37+ 服务端游标），
     * fetchSize 给正整数（如 1000）。两方案二选一，本章用前者（零配置）。</p>
     */
    @Select("SELECT id, order_no, username, amount, status, create_time FROM biz_order ORDER BY id")
    @Options(fetchSize = Integer.MIN_VALUE, resultSetType = ResultSetType.FORWARD_ONLY)
    Cursor<Order> streamAll();

    /** 批量插入（foreach，每批由调用方控制在 1000 条以内） */
    int insertBatch(@Param("list") List<Order> list);
}

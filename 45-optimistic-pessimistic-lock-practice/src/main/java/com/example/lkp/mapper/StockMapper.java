package com.example.lkp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.lkp.entity.Stock;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 库存 Mapper：手写 SQL 路径（乐观锁/悲观锁走这里，插件只管 MP 方法链）。
 */
public interface StockMapper extends BaseMapper<Stock> {

    /**
     * 无锁扣减（反面教材）：自增原子但读-改-写整体不原子——
     * 两个事务都读到 stock=10，都执行 -1，最终结果 9（丢了一次扣减）。
     */
    @Update("UPDATE stock SET stock = stock - 1, update_time = NOW() WHERE id = #{id} AND stock > 0")
    int deductNone(@Param("id") Long id);

    /**
     * 乐观锁扣减（手写路径，自己拼 version 条件——插件不拦 @Update）：
     * 只有「我读到的 version 还没被别人改过」才执行成功；
     * 影响行数 0 = 冲突，由调用方决定重试或失败。
     */
    @Update("UPDATE stock SET stock = stock - 1, version = version + 1, update_time = NOW() " +
            "WHERE id = #{id} AND stock > 0 AND version = #{version}")
    int deductOptimistic(@Param("id") Long id, @Param("version") Integer version);

    /**
     * 悲观锁读：FOR UPDATE 给行加排他锁，其他事务的相同查询/更新阻塞——
     * 正确但串行化，吞吐随并发下降（锁等待）。必须在事务内使用，
     * 锁随事务提交/回滚释放。
     */
    @Select("SELECT id, product_name, stock, version, update_time FROM stock WHERE id = #{id} FOR UPDATE")
    Stock selectByIdForUpdate(@Param("id") Long id);
}

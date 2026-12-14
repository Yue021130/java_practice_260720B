package com.example.lkp.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 配置：分页插件 + 乐观锁插件。
 *
 * <p>OptimisticLockerInnerInterceptor 的作用点：updateById 时自动在
 * SET 里 version=version+1、WHERE 里追加 version=旧值——「带条件的
 * 原子更新」由插件代劳，业务代码不用手写。</p>
 *
 * <p>注意边界（八股）：插件只拦截走 MyBatis-Plus 方法链的更新
 * （updateById/update(entity, wrapper)）；手写 @Update SQL 必须
 * 自己拼 version 条件，否则乐观锁形同虚设（StockDeductService
 * 的手写路径有对照注释）。</p>
 */
@Configuration
public class MyBatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 乐观锁插件要在分页之前（先改 SQL 再统计）
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}

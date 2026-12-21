package com.example.tlc.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.tlc.entity.Product;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface ProductMapper extends BaseMapper<Product> {

    /** 热度 TopN：预热选品依据 */
    List<Product> selectTopByViewCount(@Param("limit") int limit);

    @Update("UPDATE biz_product SET view_count = view_count + 1 WHERE id = #{id}")
    int incrViewCount(@Param("id") Long id);
}

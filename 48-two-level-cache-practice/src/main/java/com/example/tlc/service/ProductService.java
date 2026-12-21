package com.example.tlc.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.tlc.cache.CacheManager;
import com.example.tlc.cache.HotColdCache;
import com.example.tlc.entity.Product;
import com.example.tlc.mapper.ProductMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 商品服务：查询走热冷二级缓存，写走「DB → 失效广播」链路。
 *
 * <p>缓存语义：getOrCreate("product") 的 HotColdCache——
 * 读多写少场景下，热点商品被 Caffeine 的 TinyLFU 留在 L1，
 * 冷数据只驻留 Redis，本地内存与总量解耦。</p>
 */
@Slf4j
@Service
public class ProductService {

    private static final String CACHE_NAME = "product";

    private final ProductMapper productMapper;
    private final CacheManager cacheManager;

    public ProductService(ProductMapper productMapper, CacheManager cacheManager) {
        this.productMapper = productMapper;
        this.cacheManager = cacheManager;
    }

    /** 详情：先走缓存，miss 回源 DB 并回填（数据变热） */
    public Product detail(Long id) {
        HotColdCache cache = cacheManager.getOrCreate(CACHE_NAME);
        Product cached = cache.get(String.valueOf(id), Product.class);
        if (cached != null) {
            return cached;
        }
        Product product = productMapper.selectById(id);
        if (product != null) {
            cache.put(String.valueOf(id), product);
            // 访问计数：热度 TopN 依据（演示简化，生产走 Redis 计数）
            productMapper.incrViewCount(id);
        }
        return product;
    }

    /** 分页：列表不进缓存（写频繁、命中率低——缓存边界的注释） */
    public IPage<Product> page(long current, long size, String name) {
        return productMapper.selectPage(new Page<>(current, size),
                new LambdaQueryWrapper<Product>()
                        .like(name != null && !name.isEmpty(), Product::getName, name)
                        .orderByDesc(Product::getViewCount));
    }

    /** 写路径：更新 DB → 删本实例 L1+Redis → 广播让其他实例失效 */
    @Transactional(rollbackFor = Exception.class)
    public Product update(Product product) {
        productMapper.updateById(product);
        cacheManager.evictWithBroadcast(CACHE_NAME, String.valueOf(product.getId()));
        log.info("商品 [{}] 已更新，失效广播已发出", product.getId());
        return productMapper.selectById(product.getId());
    }

    /** 预热：把热度 TopN 加载进 L1（大促前/重启后手动触发） */
    public int warmup(int topN) {
        List<Long> hotIds = productMapper.selectTopByViewCount(topN).stream()
                .map(Product::getId)
                .collect(Collectors.toList());
        return cacheManager.warmup(CACHE_NAME, hotIds, id -> productMapper.selectById(id));
    }
}

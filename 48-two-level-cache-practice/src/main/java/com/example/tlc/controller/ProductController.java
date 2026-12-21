package com.example.tlc.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.tlc.cache.CacheManager;
import com.example.tlc.cache.HotColdCache;
import com.example.tlc.common.Result;
import com.example.tlc.entity.Product;
import com.example.tlc.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

/**
 * 商品接口：查询走热冷二级缓存，写触发失效广播。
 */
@Tag(name = "商品")
@RestController
@RequestMapping("/api/product")
public class ProductController {

    private final ProductService productService;
    private final CacheManager cacheManager;

    public ProductController(ProductService productService, CacheManager cacheManager) {
        this.productService = productService;
        this.cacheManager = cacheManager;
    }

    @Operation(summary = "商品详情（热冷二级缓存）")
    @GetMapping("/{id}")
    public Result<Product> detail(@PathVariable Long id) {
        return Result.ok(productService.detail(id));
    }

    @Operation(summary = "商品分页（列表不走缓存——缓存边界）")
    @GetMapping("/page")
    public Result<IPage<Product>> page(@RequestParam(defaultValue = "1") long current,
                                       @RequestParam(defaultValue = "10") long size,
                                       @RequestParam(required = false) String name) {
        return Result.ok(productService.page(current, size, name));
    }

    @Operation(summary = "更新商品（写路径：DB→失效广播）")
    @PutMapping
    public Result<Product> update(@RequestBody Product product) {
        return Result.ok(productService.update(product));
    }

    @Operation(summary = "只发失效广播不动库（广播演示专用）")
    @PostMapping("/{id}/evict-broadcast")
    public Result<String> evictBroadcast(@PathVariable Long id) {
        cacheManager.broadcastOnly("product", String.valueOf(id));
        return Result.ok("失效广播已发出——另一实例的 L1 应已清理（对照缓存监控页的收发计数）");
    }

    @Operation(summary = "缓存监控：L1 命中率/容量/广播收发计数")
    @GetMapping("/cache/stats")
    public Result<Map<String, Object>> cacheStats() {
        Map<String, Object> map = new HashMap<>();
        HotColdCache cache = cacheManager.getOrCreate("product");
        map.put("l1HitRate", cache.l1HitRate());
        map.put("l1Size", cache.l1Size());
        map.put("evictPublished", cacheManager.getEvictPublished());
        map.put("evictReceived", cacheManager.getEvictReceived());
        return Result.ok(map);
    }

    @Operation(summary = "预热：把热度 TopN 加载进 L1")
    @PostMapping("/cache/warmup")
    public Result<String> warmup(@RequestParam(defaultValue = "20") int topN) {
        int loaded = productService.warmup(topN);
        return Result.ok("预热完成：" + loaded + " 条热数据已加载进本地缓存");
    }
}

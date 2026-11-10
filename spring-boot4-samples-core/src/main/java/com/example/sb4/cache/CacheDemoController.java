package com.example.sb4.cache;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 生产实践㉑:端到端观察 Caffeine 命中效果。
 *
 * <p>验证:
 * <pre>
 * curl http://localhost:8080/cache/products/A001
 * curl http://localhost:8080/cache/products/A001   # 第二次:命中缓存,不再触发真实查询
 * curl http://localhost:8080/cache/stats
 * </pre>
 */
@RestController
public class CacheDemoController {

    private final CatalogService catalogService;

    public CacheDemoController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/cache/products/{sku}")
    public Map<String, Object> product(@PathVariable String sku) {
        return Map.of(
                "sku", sku,
                "result", catalogService.findById(sku));
    }

    @GetMapping("/cache/stats")
    public Map<String, Object> stats() {
        return Map.of(
                "feature", "@Cacheable + Caffeine(容量与过期由 spring.cache.caffeine.spec 配置)",
                "backingStoreInvocations", catalogService.backingStoreInvocations(),
                "backingStoreMillisTotal", catalogService.backingStoreMillis(),
                "rule", "同一 sku 第二次请求命中缓存,真实查询次数不增加");
    }
}

package com.example.sb4.versioning;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 新特性①:Spring Framework 7 原生 API 版本化(Boot 3 没有内置实现)。
 *
 * <p>Boot 3:只能自己实现 {@code ApiVersionResolver} / RequestCondition。
 * <p>Boot 4:直接在映射注解上加 {@code version} 属性,
 * 再通过 {@link ApiVersioningConfig}(代码方式)或 application.yml 的
 * {@code spring.mvc.apiversion.*}(属性方式)启用。
 *
 * <p>验证:
 * <pre>
 * curl 'http://localhost:8080/api/products/1?api-version=1.0'   # 旧版结构
 * curl 'http://localhost:8080/api/products/1?api-version=2.0'   # 新版(多了 description)
 * curl 'http://localhost:8080/api/products/1'                   # 没有版本 → 404/错误(演示 required/default 行为)
 * </pre>
 */
@RestController
@RequestMapping("/api/products")
public class ApiVersioningController {

    private final List<ProductV1> v1Products = List.of(
            new ProductV1(1L, "Spring Boot 4 实战", BigDecimal.valueOf(99.0)));

    private final List<ProductV2> v2Products = List.of(
            new ProductV2(1L, "Spring Boot 4 实战", "从 Boot 3 平滑升级到 Boot 4 的全特性指南",
                    BigDecimal.valueOf(99.0), "CNY"));

    /** 版本 1.0 的响应结构:无 description 字段。 */
    @GetMapping(value = "/{id}", version = "1.0")
    public ProductV1 getV1(@PathVariable Long id) {
        return v1Products.stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("product not found"));
    }

    /** 版本 2.0 的响应结构:增加 description 与 currency。 */
    @GetMapping(value = "/{id}", version = "2.0")
    public ProductV2 getV2(@PathVariable Long id) {
        return v2Products.stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("product not found"));
    }

    /** 不标注 version 的方法:表现对所有版本的兼容结尾点(与版本化无冲突)。 */
    @GetMapping
    public List<String> versions() {
        return List.of("1.0", "2.0");
    }

    record ProductV1(Long id, String name, BigDecimal price) {
    }

    record ProductV2(Long id, String name, String description, BigDecimal price, String currency) {
    }
}

package com.example.sb4.reactive;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * 生产实践:注解式响应式 Controller(全链路非阻塞)。
 *
 * <p>与阻塞式 MVC 的差异:返回 Flux/Mono;404 用 Mono&lt;ResponseEntity&gt; 而不是抛异常;
 * 提交新数据用 {@code @RequestBody} 同样生效(Jackson 3 渲染在 event-loop 上)。
 *
 * <p>验证:
 * <pre>
 * curl http://localhost:8083/reactive/products
 * curl http://localhost:8083/reactive/products/1
 * curl -X POST http://localhost:8083/reactive/products -H 'Content-Type: application/json' -d '{"name":"键盘"}'
 * </pre>
 */
@RestController
@RequestMapping("/reactive/products")
public class ProductController {

    private final ProductRepository repository;

    ProductController(ProductRepository repository) {
        this.repository = repository;
    }

    Flux<Product> all() {
        return repository.findAll();
    }

    /** 单查:查不到 → 404(响应式写法:switchIfEmpty 接一个 notFound)。 */
    @GetMapping("/{id}")
    Mono<org.springframework.http.ResponseEntity<Product>> byId(@PathVariable Long id) {
        return repository.findById(id)
                .map(org.springframework.http.ResponseEntity::ok)
                .defaultIfEmpty(org.springframework.http.ResponseEntity.notFound().build());
    }

    /** 新增:201(返回建好的记录)。 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<Product> create(@RequestBody Product product) {
        return repository.save(product);
    }

    /** 列表。 */
    @GetMapping
    Flux<Product> list() {
        return repository.findAll();
    }

    /** 统计接口,演示派生查询。 */
    @GetMapping("/count")
    Mono<Map<String, Long>> count() {
        return repository.count().map(c -> Map.of("count", c));
    }
}

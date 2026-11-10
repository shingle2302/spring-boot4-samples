package com.example.sb4.reactive;

import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

/**
 * 生产实践:R2DBC 响应式仓储。
 *
 * <p>方法返回 Flux/Mono,不阻塞任何线程;
 * Boot 检测 r2dbc-h2 后自动装配 ConnectionFactory。
 */
public interface ProductRepository extends ReactiveCrudRepository<Product, Long> {

    Mono<Product> findByName(String name);
}

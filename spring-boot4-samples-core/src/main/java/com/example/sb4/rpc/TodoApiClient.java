package com.example.sb4.rpc;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * 新特性②:RPC 风格的声明式 HTTP 客户端(HTTP Service 接口,@HttpExchange 一族)。
 *
 * <p>像写 Feign / Dubbo 接口一样,把远程 API 定义成一个 Java 接口:
 * 调用方注入 {@link TodoApiClient} 就能像调用本地方法一样发起 HTTP 调用,
 * 底层由 Boot 4 的 RestClient(Spring Boot 4 与 RestTemplate 的替代品)适配。
 *
 * <p>对比 Boot 3:Boot 3 已有 @HttpExchange 雏形,但 Boot 4 的 HTTP 接口默认走
 * RestClient 适配器,配合 Boot 模块化后的 {@code spring-boot-http-client} 更轻量。
 */
public interface TodoApiClient {

    /** GET /todos/{id},参数绑定与 @RequestMapping 语义一致。 */
    @GetExchange("/todos/{id}")
    TodoDto findById(@PathVariable Long id);

    /** 带请求体的 POST 调用。 */
    @PostExchange("/todos")
    TodoDto create(@RequestBody TodoDto todo);

    record TodoDto(Long userId, Long id, String title, Boolean completed) {
    }
}

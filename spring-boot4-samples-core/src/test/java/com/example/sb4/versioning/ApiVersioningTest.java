package com.example.sb4.versioning;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证①:同一个 URL,不同 api-version 路由到不同的方法/响应结构。
 *
 * <p>测试通过 RANDOM_PORT 走真实 Servlet 容器(真实的请求生命周期),
 * 客户端直接使用 Boot 4 的标准 HTTP 客户端 RestClient。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        // 测试环境禁用 gRPC 服务器(唯一的 gRPC 测试单独启用),避免端口冲突;
        // 同时排除 Artemis/JMS 自动配置(内嵌 Broker 只在 JMS 测试里启动)
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
class ApiVersioningTest {

    @LocalServerPort
    private int port;

    private RestClient rest;

    @BeforeEach
    void setUp() {
        this.rest = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void v1ResponseStructure() {
        String body = rest.get().uri("/api/products/1?api-version=1.0").retrieve().body(String.class);
        assertTrue(body.contains("Spring Boot 4 实战"));
        assertFalse(body.contains("description"), "v1 响应不应包含 description");
    }

    @Test
    void v2ResponseStructure() {
        String body = rest.get().uri("/api/products/1?api-version=2.0").retrieve().body(String.class);
        assertTrue(body.contains("description"));
        assertTrue(body.contains("currency"));
    }

    @Test
    void unversionedEndpointStillWorks() {
        assertEquals("[\"1.0\",\"2.0\"]", rest.get().uri("/api/products").retrieve().body(String.class));
    }
}

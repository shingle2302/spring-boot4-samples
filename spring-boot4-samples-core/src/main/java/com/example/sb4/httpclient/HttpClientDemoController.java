package com.example.sb4.httpclient;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * 新特性⑫:HTTP 客户端统一配置(spring.http.client.* / spring.http.clients.*)。
 *
 * <p>Boot 4 把所有 HTTP 客户端(RestClient / RestTemplate / WebClient / Http Exchange 客户端)
 * 的工厂选择与超时/重定向/SSL Bundle 收拢到统一属性,并且默认工厂从
 * SimpleClientHttpRequestFactory 改成了 JDK HttpClient。
 *
 * <p>application.yml:
 * <pre>
 * spring.http.client.connect-timeout: 3s     # 全局连接超时
 * spring.http.client.read-timeout: 10s       # 全局读取超时
 * # spring.http.clients.imperative.factory: jdk / http-components / jetty
 * # spring.http.serviceclient.*: 仅作用于 @HttpExchange 声明式客户端
 * </pre>
 *
 * <p>验证:下面的端点用 Boot 自动装配、应用了上述属性的 RestClient 调本应用自己。
 * <pre>
 * curl 'http://localhost:8080/httpclient/self-call'
 * </pre>
 */
@RestController
public class HttpClientDemoController {

    private final RestClient restClient;

    public HttpClientDemoController(RestClient.Builder builder,
            @Value("${demo.self-base-url:http://localhost:8080}") String selfBaseUrl) {
        // builder 由 Boot 自动配置:已应用 spring.http.client.* 的超时/重定向等设置
        this.restClient = builder.baseUrl(selfBaseUrl).build();
    }

    @GetMapping("/httpclient/self-call")
    public Map<String, Object> selfCall() {
        var result = restClient.get().uri("/api/products").retrieve().toEntity(String.class);
        return Map.of(
                "feature", "spring.http.client.* 统一配置的 RestClient(默认 JDK HttpClient)",
                "selfCallStatus", result.getStatusCode().value(),
                "selfCallBody", result.getBody());
    }
}

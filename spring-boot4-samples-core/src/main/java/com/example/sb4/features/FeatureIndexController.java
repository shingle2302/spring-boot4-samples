package com.example.sb4.features;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 一个入口页面,列出所有示例的特性与验证命令。
 */
@RestController
public class FeatureIndexController {

    @GetMapping("/")
    public Map<String, Object> index() {
        Map<String, Object> demos = new LinkedHashMap<>();
        demos.put("1. API 版本化(Spring Framework 7 原生)",
                "GET /api/products/1?api-version=1.0 / ?api-version=2.0");
        demos.put("2. RPC 风格声明式 HTTP 客户端(@HttpExchange)",
                "GET /rpc/todo?id=1");
        demos.put("3. GraphQL(Spring GraphQL 2.0)",
                "POST /graphql 或打开 /graphiql");
        demos.put("4. Jackson 3(tools.jackson 命名空间)",
                "GET /jackson/order,GET /jackson/order-pretty,POST /jackson/order");
        demos.put("5. 框架级重试/限流(@Retryable / @ConcurrencyLimit)",
                "GET /resilience/charge,GET /resilience/work/{line},GET /resilience/limit-stats");
        demos.put("6. JSpecify 空安全(@NullMarked)",
                "GET /nullsafety/greet?name=opencode");
        demos.put("7. BeanRegistrar 程序化注册 Bean",
                "GET /beans");
        demos.put("8. Starter 模块化重命名(web → webmvc 等)",
                "见 pom.xml 注释与 README.md");
        demos.put("9. JmsClient 流式 JMS 客户端(Framework 7)",
                "POST /jms/send?text=... → GET /jms/receive(内嵌 Artemis)");
        demos.put("10. gRPC 一等支持(Boot 4.1)",
                "GET /grpc/hello?name=...;或 grpcurl localhost:9090");
        demos.put("11. RestTestClient + @MockitoBean",
                "见 test 里 http包(测试代码)");
        demos.put("12. HTTP 客户端统一配置(spring.http.client.*)",
                "GET /httpclient/self-call(默认 JDK HttpClient)");
        demos.put("13. HttpHeaders API 重写(Framework 7)",
                "curl -H 'X-Trace-Id: 42' http://localhost:8080/headers/echo");
        demos.put("14. @NullUnmarked 局部解除空安全标记(JSpecify)",
                "GET /unmarked/tidy?text=hello");
        demos.put("15. 虚拟线程全栈配置(spring.threads.virtual.enabled)",
                "GET /vthreads/info(观察 isVirtual)");
        demos.put("16. H2 Console 独立模块(Boot 4 拆分)",
                "浏览器打开 http://localhost:8080/h2-console");
        demos.put("17. Actuator SBOM 端点(Boot 4 actuator)",
                "curl http://localhost:8080/actuator/sbom/application");
        demos.put("18. 安全基线(Spring Security 7)",
                "curl http://localhost:8080/security/me(匿名 401,-u admin:… 200)");
        demos.put("19. Actuator 生产分层管理",
                "health 匿名可查;其余管理端点需 ADMIN 角色");
        demos.put("20. 性能基线(HTTP/2/压缩/优雅停机)",
                "见 application.yml(server.* / lifecycle.*)");
        demos.put("21. 本地缓存 @Cacheable + Caffeine",
                "GET /cache/products/A001 ×2 → GET /cache/stats 观察命中");
        demos.put("22. 入参校验(Jakarta Validation 3.1)",
                "POST /validation/orders(400 带字段级明细)");

        return Map.of(
                "greeting", "Spring Boot 4 新特性示例(对照 Boot 3)",
                "basePackage", "com.example.sb4",
                "demos", demos);
    }
}

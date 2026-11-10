package com.example.sb4.oauth2.resource;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * 生产实践:服务间调用全链路离线 e2e(RANDOM_PORT 真实链路)。
 *
 * <p>JDK 内置 HttpServer 模拟授权服务器的 token 端点(返回测试私钥签发的 JWT);
 * 验签 decoder 引入同一个测试公钥。/api/self 按 client_credentials 从 stub 取 token,
 * 再自调用受保护的 /api/products/42 —— 不依赖真实授权服务器进程即可验证全闭环。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class ServiceToServiceSelfCallE2eTest {

    private static final java.security.KeyPair KEYS = TestKeys.generateRsa();

    @Autowired
    private RestTestClient rest;

    /** 与 chain 测试一致的离线验签:接管 Boot 自动装配的 JwtDecoder。 */
    @TestConfiguration(proxyBeanMethods = false)
    static class OfflineJwtDecoderConfig {
        @Bean
        JwtDecoder jwtDecoder() {
            return NimbusJwtDecoder.withPublicKey((java.security.interfaces.RSAPublicKey) KEYS.getPublic()).build();
        }
    }

    @DynamicPropertySource
    static void stubAuthorizationServer(DynamicPropertyRegistry registry) throws Exception {
        // stub token 端点:任何客户端凭证都放行,返回测试私钥签好的 access_token
        var server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/oauth2/token", exchange -> {
            String body = "{\"access_token\":\"" + TestKeys.signJwt(KEYS, "service-demo",
                    Map.of("scope", "api.read")) + "\",\"token_type\":\"Bearer\",\"expires_in\":300}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();

        registry.add("spring.security.oauth2.client.provider.local-as.token-uri",
                () -> "http://127.0.0.1:" + server.getAddress().getPort() + "/oauth2/token");
    }

    @Test
    void selfCallFetchesTokenAndReadsProtectedEndpoint() {
        rest.get().uri("/api/self")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.result.id").isEqualTo(42)
                .jsonPath("$.result.name").isEqualTo("product-42");
    }
}

package com.example.sb4.oauth2.resource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产实践:资源服务器过滤器链的离线确定性测试(RANDOM_PORT 走真实过滤器链)。
 *
 * <p>测试提供本地 JwtDecoder(测试现场生成的 RSA 公钥),Boot 自带的
 * JwtDecoder 装配全部 @ConditionalOnMissingBean,自动让位 —— 不依赖真实
 * 授权服务器进程,token 也由测试私钥现场签,401/200/403 语义全部可断言。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
class ResourceServerChainTest {

    static final java.security.KeyPair KEYS = TestKeys.generateRsa();

    @Autowired
    private TestRestTemplate rest;

    /** 本地离线验签:用测试公钥构建 JwtDecoder,接管 Boot 自动装配的 decoder。 */
    @TestConfiguration(proxyBeanMethods = false)
    static class OfflineJwtDecoderConfig {
        @Bean
        JwtDecoder jwtDecoder() {
            return NimbusJwtDecoder.withPublicKey((java.security.interfaces.RSAPublicKey) KEYS.getPublic()).build();
        }
    }
    @Test
    void missingTokenIsUnauthorized() {
        assertEquals(401, rest.getForEntity("/api/products/1", String.class).getStatusCode().value());
    }

    @Test
    void validJwtAllowsRead() {
        var response = singleAuth("api.read").getForEntity("/api/products/42", String.class);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("product-42"), response.getBody());
    }

    @Test
    void writeRequiresApiWriteScope() {
        var forbidden = singleAuth("api.read").exchange("/api/products",
                org.springframework.http.HttpMethod.POST, null, String.class);
        assertEquals(403, forbidden.getStatusCode().value());

        var allowed = singleAuth("api.read api.write").exchange("/api/products",
                org.springframework.http.HttpMethod.POST, new org.springframework.http.HttpEntity<>("x"), String.class);
        assertEquals(200, allowed.getStatusCode().value());
    }

    @Test
    void meShowsClaimsAndAuthorities() {
        var response = singleAuth("api.read").getForEntity("/api/me", String.class);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("service-demo"), response.getBody());
        assertTrue(response.getBody().contains("SCOPE_api.read"), response.getBody());
    }

    private TestRestTemplate singleAuth(String scopes) {
        var template = new TestRestTemplate();
        // 继承注入实例的 rootUri(RANDOM_PORT 本地地址),否则相对 URI 到 JDK client 会报"undefined scheme"
        template.getRestTemplate()
                .setUriTemplateHandler(rest.getRestTemplate().getUriTemplateHandler());
        template.getRestTemplate().getInterceptors().add((request, body, execution) -> {
            request.getHeaders().setBearerAuth(TestKeys.signJwt(KEYS, "service-demo", Map.of("scope", scopes)));
            return execution.execute(request, body);
        });
        return template;
    }
}

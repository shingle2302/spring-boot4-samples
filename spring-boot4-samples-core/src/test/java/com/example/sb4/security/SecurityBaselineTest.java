package com.example.sb4.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 生产实践⑱:安全基线回归测试(RANDOM_PORT 走真实过滤器链)。
 *
 * <ul>
 *   <li>匿名访问受保护 API → 401(Basic Challenge)</li>
 *   <li>演示用户(admin)带 Basic 凭证 → 200</li>
 *   <li>公开端点匿名可达(演示页恒开放)</li>
 * </ul>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureTestRestTemplate
class SecurityBaselineTest {

    private static final String ADMIN_PASSWORD = "Sb4Demo!2028";

    @Autowired
    private TestRestTemplate rest;

    @Test
    void protectedEndpointRejectsAnonymous() {
        var response = rest.getForEntity("/security/me", String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
    }

    @Test
    void adminSeesOwnIdentityWithBasicAuth() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("admin", ADMIN_PASSWORD);
        var response = rest.exchange("/security/me", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void publicEndpointsRemainOpen() {
        assertEquals(HttpStatus.OK, rest.getForEntity("/", String.class).getStatusCode());
        assertEquals(HttpStatus.OK, rest.getForEntity("/unmarked/tidy?text=hi", String.class).getStatusCode());
    }
}

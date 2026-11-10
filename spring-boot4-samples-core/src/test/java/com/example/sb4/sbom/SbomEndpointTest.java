package com.example.sb4.sbom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 新特性⑰:Actuator SBOM 端点(Boot 4 {@code spring-boot-actuator} 的
 * {@code org.springframework.boot.actuate.sbom} 包)验证。
 *
 * <p>用 {@code GET /actuator/sbom/{id}} 按 ID 拿到打包产物里的 SBOM 文件;
 * 默认 ID 是 {@code application},媒体类型按 application.yml 中的
 * {@code management.endpoint.sbom.application.media-type} 识别
 * (cyclonedx/spdx/syft 三类)。这里用最小 CycloneDX JSON 验证链路。
 *
 * <p>真实项目:加 cyclonedx-maven-plugin 在 package 阶段生成 SBOM 并打进 jar。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureTestRestTemplate
class SbomEndpointTest {

    private static final String ADMIN_PASSWORD = "Sb4Demo!2028";

    @Autowired
    private TestRestTemplate rest;

    @Test
    void sbomEndpointServesCycloneDxDocument() {
        HttpMethod method = HttpMethod.GET;
        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("admin", ADMIN_PASSWORD);

        ResponseEntity<String> response =
                rest.exchange("/actuator/sbom/application", method, new HttpEntity<>(headers), String.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("\"bomFormat\": \"CycloneDX\""),
                "SBOM 端点应返回 CycloneDX 文档:" + response.getHeaders().getContentType());
        assertEquals("application/vnd.cyclonedx+json",
                String.valueOf(response.getHeaders().getContentType()));
    }

    @Test
    void sbomEndpointRequiresAdmin() {
        assertEquals(HttpStatus.UNAUTHORIZED,
                rest.getForEntity("/actuator/sbom/application", String.class).getStatusCode());
    }
}

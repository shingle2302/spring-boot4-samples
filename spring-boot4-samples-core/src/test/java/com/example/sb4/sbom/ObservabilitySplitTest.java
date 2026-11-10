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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产实践⑲:Actuator 生产分层(SecurityConfig 的授权规则)验证。
 *
 * <ul>
 *   <li>/actuator/health 匿名 200(K8s liveness/readiness 探针)</li>
 *   <li>/actuator/metrics 匿名 401,ADMIN Basic 凭证 200</li>
 * </ul>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.grpc.server.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureTestRestTemplate
class ObservabilitySplitTest {

    private static final String ADMIN_PASSWORD = "Sb4Demo!2028";

    @Autowired
    private TestRestTemplate rest;

    @Test
    void healthIsAnonymousForProbes() {
        var response = rest.getForEntity("/actuator/health", String.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody() != null && response.getBody().contains("UP"));
        // show-details=when-authorized:匿名不暴露组件明细
        assertFalse(response.getBody() != null && response.getBody().contains("diskSpace"));
    }

    @Test
    void managementEndpointsRequireAdmin() {
        assertEquals(HttpStatus.UNAUTHORIZED, rest.getForEntity("/actuator/metrics", String.class).getStatusCode());

        HttpHeaders headers = new HttpHeaders();
        headers.setBasicAuth("admin", ADMIN_PASSWORD);
        ResponseEntity<String> authorized =
                rest.exchange("/actuator/metrics", HttpMethod.GET, new HttpEntity<Void>(headers), String.class);
        assertEquals(HttpStatus.OK, authorized.getStatusCode());
        assertNotNull(authorized.getBody());
        assertTrue(authorized.getBody().contains("\"names\""),
                "ADMIN 应能看到 metrics 端点的指标名列表");
    }
}

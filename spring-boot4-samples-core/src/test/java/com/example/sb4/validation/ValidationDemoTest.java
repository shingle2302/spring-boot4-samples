package com.example.sb4.validation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 生产实践㉒:Jakarta Validation 3.1 校验链回归(Jackson 3 record 绑定 → @Valid → 400 明细)。
 */
@SpringBootTest(properties = {
        "spring.grpc.server.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureRestTestClient
class ValidationDemoTest {

    @Autowired
    private RestTestClient restTestClient;

    @Test
    void invalidPayloadIsRejectedWithFieldDetails() {
        restTestClient.post().uri("/validation/orders")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body("""
                        {"sku":"PIZZA","quantity":0}
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.type").isEqualTo("validation-failed")
                .jsonPath("$.errors").isArray()
                .jsonPath("$.errors.length()").isEqualTo(2); // sku 格式非法 + quantity 必须为正
    }

    @Test
    void validPayloadCreatesOrder() {
        restTestClient.post().uri("/validation/orders")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body("""
                        {"sku":"sku-a1","quantity":3,"channelTick":7}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.orderId").isNotEmpty();
    }
}

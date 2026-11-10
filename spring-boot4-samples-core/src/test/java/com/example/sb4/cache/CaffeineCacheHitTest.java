package com.example.sb4.cache;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 生产实践㉑:Caffeine 命中行为回归。
 *
 * <p>两次请求同一 sku,慢的真实查询只用执行一次;
 * 换一个 sku 会再触发一次(证明不是"把整个控制器响应也缓存了")。
 * 计数直接读 {@link CatalogService#backingStoreInvocations()>(真实查询的调用次数),
 * 端点本身仅做状态断言。
 */
@SpringBootTest(properties = {
        "spring.grpc.server.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureRestTestClient
class CaffeineCacheHitTest {

    @Autowired
    private RestTestClient restTestClient;

    @Autowired
    private CatalogService catalogService;

    @Test
    void secondRequestIsServedFromCache() {
        int baseline = catalogService.backingStoreInvocations();

        restTestClient.get().uri("/cache/products/A001").exchange().expectStatus().isOk();
        restTestClient.get().uri("/cache/products/A001").exchange().expectStatus().isOk();
        restTestClient.get().uri("/cache/products/B002").exchange().expectStatus().isOk();
        restTestClient.get().uri("/cache/stats").exchange().expectStatus().isOk();

        assertThat(catalogService.backingStoreInvocations() - baseline)
                .as("缓存应命中:A001 第二次直接读缓存不触发真实查询")
                .isEqualTo(2);
    }
}

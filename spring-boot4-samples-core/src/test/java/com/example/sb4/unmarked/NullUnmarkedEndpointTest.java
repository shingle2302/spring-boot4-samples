package com.example.sb4.unmarked;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * 新特性⑭:{@code @NullUnmarked}(JSpecify)端点行为验证。
 *
 * <p>与 {@code RestTestClientAndMockitoBeanTest} 使用完全相同的上下文属性,
 * 会复用同一个缓存的测试上下文(测试速度更快)。
 */
@SpringBootTest(properties = {
        "spring.grpc.server.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureRestTestClient
class NullUnmarkedEndpointTest {

    @Autowired
    private RestTestClient restTestClient;

    @Test
    void markedRegionToleratesNullWithoutNullable() {
        // LegacyTextFormatter 在 @NullUnmarked 包里自由返回 null,无需 @Nullable
        restTestClient.get().uri("/unmarked/tidy?text=hello")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.tidyOutside").isEqualTo("hello");

        // 演示未传参分支:text=null → tidy() 返回 null,
        // @NullUnmarked 包里这一路完全不经编译器检查,由调用方手动判空兜底
        restTestClient.get().uri("/unmarked/tidy")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.tidyOutside").isEqualTo("null")
                .jsonPath("$.isEmpty").isEqualTo(true);
    }
}

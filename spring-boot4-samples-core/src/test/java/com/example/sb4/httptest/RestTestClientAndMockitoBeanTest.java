package com.example.sb4.httptest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.example.sb4.nullsafety.GreetingService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * 新特性⑪:测试侧的两个轮换。
 *
 * <ul>
 *   <li><b>RestTestClient</b>(Framework 7 新 API,org.springframework.test.web.servlet.client):
 *       统一了 MVC 与 WebFlux 两个测试世界,逐步取代 WebTestClient / TestRestTemplate。
 *       Boot 侧通过 @AutoConfigureRestTestClient 注入,MOCK 环境下绑定 MockMvc。</li>
 *   <li><b>@MockitoBean</b>(Spring Framework 7 测试上下文):取代已删除的 Boot 3 的
 *       {@code @MockBean},按类型替换/注册 Mock Bean。</li>
 * </ul>
 */
@SpringBootTest(properties = {
        "spring.grpc.server.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.artemis.autoconfigure.ArtemisAutoConfiguration,org.springframework.boot.jms.autoconfigure.JmsAutoConfiguration"})
@AutoConfigureRestTestClient
class RestTestClientAndMockitoBeanTest {

    @Autowired
    private RestTestClient restTestClient;

    /** 按类型把真实的 GreetingService 换成 Mockito Mock。 */
    @MockitoBean
    private GreetingService greetingService;

    @Test
    void usesMockedServiceThroughRestTestClient() {
        when(greetingService.greet(eq("opencode"), any())).thenReturn("mocked-greeting");

        restTestClient.get().uri("/nullsafety/greet?name=opencode")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.result").isEqualTo("mocked-greeting");
    }
}

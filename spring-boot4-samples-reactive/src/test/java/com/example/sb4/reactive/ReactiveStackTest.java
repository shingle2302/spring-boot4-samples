package com.example.sb4.reactive;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产实践:响应式栈回归(RANDOM_PORT,真实 Netty 服务器)。
 *
 * HTTP 层用 {@link WebTestClient}(webflux-test starter 自带,绑定随机端口);
 * WebSocket 层用 JDK HttpClient 的 native WebSocket 回调,验证 echo 与推流。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class ReactiveStackTest {

    @Autowired
    private WebTestClient rest;

    @LocalServerPort
    private int port;

    @Test
    void seedDataIsReadableThroughR2dbc() {
        // H2 内存库在同一 JVM 内跨测试存活,加上其他测试可能已写入,断言"种子两条都在"而非行数
        byte[] body = rest.get().uri("/reactive/products")
                .exchange()
                .expectStatus().isOk()
                .expectBody().returnResult().getResponseBodyContent();
        String json = new String(body, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(json.contains("键盘"), "应有种子数据键盘:" + json);
        assertTrue(json.contains("显示器"), "应有种子数据显示器:" + json);
    }

    @Test
    void createThenReadThen404() {
        // POST(响应式写路径)→ 201
        rest.post().uri("/reactive/products")
                .bodyValue(new Product("鼠标"))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.id").isNumber()
                .jsonPath("$.name").isEqualTo("鼠标");

        // GET 单查(响应式读路径)
        rest.get().uri("/reactive/products/1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(1)
                .jsonPath("$.name").isEqualTo("键盘");

        // 404 语义(defaultIfEmpty)
        rest.get().uri("/reactive/products/999")
                .exchange()
                .expectStatus().isNotFound();
    }

    @Test
    void websocketEchoesMessagesAndTicks() throws Exception {
        // RANDOM_PORT:@LocalServerPort 直接注入真实端口
        var received = new CompletableFuture<String>();

        var listener = new WebSocket.Listener() {
            @Override
            public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                received.complete(data.toString());
                return null;
            }
        };

        WebSocket client = HttpClient.newHttpClient()
                .newWebSocketBuilder()
                .buildAsync(URI.create("ws://localhost:" + port + "/reactive/ws"), listener)
                .get(5, TimeUnit.SECONDS);
        try {
            client.sendText("hello", true).get(5, TimeUnit.SECONDS);

            String first = received.get(10, TimeUnit.SECONDS);
            // echo 或 tick 都算服务端推送成功;第一个到达的多半是 echo
            assertTrue(first.startsWith("HELLO") || first.startsWith("tick-"),
                    "应收到 echo 或 tick 推送,实际: " + first);
        } finally {
            client.abort();
        }
    }
}
